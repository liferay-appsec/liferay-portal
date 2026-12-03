/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.fips.internal.scheduler;

import com.liferay.petra.function.UnsafeConsumer;
import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.orm.ActionableDynamicQuery;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.OrderFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.PasswordTracker;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.UserConstants;
import com.liferay.portal.kernel.scheduler.SchedulerJobConfiguration;
import com.liferay.portal.kernel.scheduler.TimeUnit;
import com.liferay.portal.kernel.scheduler.TriggerConfiguration;
import com.liferay.portal.kernel.security.fips.FIPSAuditEvent;
import com.liferay.portal.kernel.security.fips.FIPSAuditUtil;
import com.liferay.portal.kernel.security.fips.FIPSModeValidator;
import com.liferay.portal.kernel.security.pwd.PasswordEncryptor;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.PasswordTrackerLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.PwdGenerator;
import com.liferay.portal.kernel.util.Time;

import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Manuele Castro
 */
@Component(enabled = false, service = SchedulerJobConfiguration.class)
public class HashPlaintextPasswordsSchedulerJobConfiguration
	implements SchedulerJobConfiguration {

	@Override
	public UnsafeConsumer<Long, Exception>
		getCompanyJobExecutorUnsafeConsumer() {

		return companyId -> _hashPlaintextPasswords(
			companyId, System.currentTimeMillis() + _RUN_TIME_LIMIT);
	}

	@Override
	public UnsafeRunnable<Exception> getJobExecutorUnsafeRunnable() {
		return () -> {
			long endTime = System.currentTimeMillis() + _RUN_TIME_LIMIT;

			AtomicBoolean plaintextPasswordsLeft = new AtomicBoolean();

			_companyLocalService.forEachCompanyId(
				companyId -> {
					if (_hashPlaintextPasswords(companyId, endTime)) {
						plaintextPasswordsLeft.set(true);
					}
				});

			if (!plaintextPasswordsLeft.get()) {

				// Stop running until the next startup enables the job again

				_componentContext.disableComponent(
					HashPlaintextPasswordsSchedulerJobConfiguration.class.
						getName());
			}
		};
	}

	@Override
	public TriggerConfiguration getTriggerConfiguration() {
		TriggerConfiguration triggerConfiguration =
			TriggerConfiguration.createTriggerConfiguration(1, TimeUnit.HOUR);

		// Start when the portal starts rather than an hour later

		triggerConfiguration.setStartDate(new Date());

		return triggerConfiguration;
	}

	@Activate
	protected void activate(ComponentContext componentContext) {
		_componentContext = componentContext;
	}

	private long _deletePasswordTrackers(long companyId)
		throws PortalException {

		ActionableDynamicQuery actionableDynamicQuery =
			_passwordTrackerLocalService.getActionableDynamicQuery();

		actionableDynamicQuery.setAddCriteriaMethod(
			dynamicQuery -> dynamicQuery.add(
				RestrictionsFactoryUtil.like(
					"password", _PASSWORD_PREFIX_NONE + StringPool.PERCENT)));
		actionableDynamicQuery.setCompanyId(companyId);
		actionableDynamicQuery.setPerformActionMethod(
			(PasswordTracker passwordTracker) ->
				_passwordTrackerLocalService.deletePasswordTracker(
					passwordTracker));

		long passwordTrackersCount = actionableDynamicQuery.performCount();

		actionableDynamicQuery.performActions();

		return passwordTrackersCount;
	}

	private List<User> _getUsers(long companyId, long previousUserId) {
		DynamicQuery dynamicQuery = _userLocalService.dynamicQuery();

		dynamicQuery.add(RestrictionsFactoryUtil.eq("companyId", companyId));
		dynamicQuery.add(RestrictionsFactoryUtil.isNotNull("password"));
		dynamicQuery.add(
			RestrictionsFactoryUtil.or(
				RestrictionsFactoryUtil.eq("passwordEncrypted", false),
				RestrictionsFactoryUtil.like(
					"password", _PASSWORD_PREFIX_NONE + StringPool.PERCENT)));
		dynamicQuery.add(
			RestrictionsFactoryUtil.ne("type", UserConstants.TYPE_GUEST));
		dynamicQuery.add(RestrictionsFactoryUtil.gt("userId", previousUserId));
		dynamicQuery.addOrder(OrderFactoryUtil.asc("userId"));

		return _userLocalService.dynamicQuery(dynamicQuery, 0, _BATCH_SIZE);
	}

	private boolean _hashPlaintextPasswords(long companyId, long endTime)
		throws PortalException {

		long deletedPasswordTrackersCount = _deletePasswordTrackers(companyId);

		long hashedPasswordsCount = 0;
		long replacedPasswordsCount = 0;

		boolean finished = false;
		long lastUserId = 0;

		while (System.currentTimeMillis() < endTime) {
			List<User> users = _getUsers(companyId, lastUserId);

			if (users.isEmpty()) {
				finished = true;

				break;
			}

			for (User user : users) {
				String password = user.getPassword();

				if (user.isPasswordEncrypted()) {
					password = password.substring(
						_PASSWORD_PREFIX_NONE.length());
				}

				if (FIPSModeValidator.isNotAllowedPassword(password)) {
					if (_updatePassword(PwdGenerator.getPassword(20), user)) {
						replacedPasswordsCount++;
					}
				}
				else if (_updatePassword(password, user)) {
					hashedPasswordsCount++;
				}
			}

			User user = users.get(users.size() - 1);

			lastUserId = user.getUserId();
		}

		if ((deletedPasswordTrackersCount == 0) &&
			(hashedPasswordsCount == 0) && (replacedPasswordsCount == 0)) {

			// Some are left if users were skipped or the run ended first

			if ((lastUserId > 0) || !finished) {
				return true;
			}

			return false;
		}

		FIPSAuditEvent fipsAuditEvent = new FIPSAuditEvent(
			"plaintext-passwords-hashed", FIPSAuditEvent.Severity.INFO);

		fipsAuditEvent.put("company-id", companyId);
		fipsAuditEvent.put(
			"deleted-password-trackers-count", deletedPasswordTrackersCount);
		fipsAuditEvent.put("hashed-passwords-count", hashedPasswordsCount);
		fipsAuditEvent.put("replaced-passwords-count", replacedPasswordsCount);

		FIPSAuditUtil.write(fipsAuditEvent);

		// Let the next run confirm that none are left

		return true;
	}

	private boolean _updatePassword(String password, User user) {
		try {
			return TransactionInvokerUtil.invoke(
				_transactionConfig,
				() -> {
					User latestUser = _userLocalService.fetchUser(
						user.getUserId());

					// Leave a user who changed after the query, by signing in
					// for example, to the next run

					if ((latestUser == null) ||
						(latestUser.getMvccVersion() !=
							user.getMvccVersion())) {

						return false;
					}

					_userLocalService.updatePassword(
						user.getUserId(), password, password,
						user.isPasswordReset(), true);

					return true;
				});
		}
		catch (Throwable throwable) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to hash the plaintext password of user " +
						user.getUserId(),
					throwable);
			}

			return false;
		}
	}

	private static final int _BATCH_SIZE = 100;

	private static final String _PASSWORD_PREFIX_NONE =
		"{" + PasswordEncryptor.TYPE_NONE + "}";

	// Stop well within the hourly interval, so runs never overlap and never
	// hold a scheduler thread for long

	private static final long _RUN_TIME_LIMIT = 30 * Time.MINUTE;

	private static final Log _log = LogFactoryUtil.getLog(
		HashPlaintextPasswordsSchedulerJobConfiguration.class);

	private static final TransactionConfig _transactionConfig =
		TransactionConfig.Factory.create(
			Propagation.REQUIRED, new Class<?>[] {Exception.class});

	@Reference
	private CompanyLocalService _companyLocalService;

	private ComponentContext _componentContext;

	@Reference
	private PasswordTrackerLocalService _passwordTrackerLocalService;

	@Reference
	private UserLocalService _userLocalService;

}