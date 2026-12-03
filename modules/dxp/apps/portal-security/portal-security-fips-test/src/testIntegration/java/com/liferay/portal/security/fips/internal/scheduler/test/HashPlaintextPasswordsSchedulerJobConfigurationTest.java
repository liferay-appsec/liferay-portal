/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.fips.internal.scheduler.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.petra.function.UnsafeConsumer;
import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.PasswordTracker;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.scheduler.SchedulerJobConfiguration;
import com.liferay.portal.kernel.security.auth.Authenticator;
import com.liferay.portal.kernel.security.auth.CompanyThreadLocal;
import com.liferay.portal.kernel.security.fips.FIPSModeValidator;
import com.liferay.portal.kernel.security.pwd.PasswordEncryptorUtil;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.PasswordTrackerLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.CompanyTestUtil;
import com.liferay.portal.kernel.test.util.PropsValuesTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.ProxyUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.security.fips.test.util.FIPSTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.service.component.ComponentContext;

/**
 * @author Manuele Castro
 */
@RunWith(Arquillian.class)
public class HashPlaintextPasswordsSchedulerJobConfigurationTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		_autoCloseable = ReflectionTestUtil.setFieldValueWithAutoCloseable(
			PasswordEncryptorUtil.class, "_PASSWORDS_ENCRYPTION_ALGORITHM",
			"PBKDF2WITHHMACSHA256/256/1300000");

		_company = CompanyTestUtil.addCompany();

		_safeCloseable = PropsValuesTestUtil.swapWithSafeCloseable(
			"FIPS_ENABLED", true);

		_schedulerJobConfiguration =
			FIPSTestUtil.
				createHashPlaintextPasswordsSchedulerJobConfiguration();

		ReflectionTestUtil.setFieldValue(
			_schedulerJobConfiguration, "_companyLocalService",
			_companyLocalService);
		ReflectionTestUtil.setFieldValue(
			_schedulerJobConfiguration, "_componentContext",
			ProxyUtil.newProxyInstance(
				ComponentContext.class.getClassLoader(),
				new Class<?>[] {ComponentContext.class},
				(proxy, method, arguments) -> {
					if (Objects.equals(method.getName(), "disableComponent")) {
						_disabledComponentNames.add((String)arguments[0]);
					}

					return null;
				}));
		ReflectionTestUtil.setFieldValue(
			_schedulerJobConfiguration, "_passwordTrackerLocalService",
			_passwordTrackerLocalService);
		ReflectionTestUtil.setFieldValue(
			_schedulerJobConfiguration, "_userLocalService", _userLocalService);
	}

	@After
	public void tearDown() throws Exception {
		_safeCloseable.close();

		_autoCloseable.close();
	}

	@Test
	public void testGetCompanyJobExecutorUnsafeConsumer() throws Exception {
		User guestUser = _userLocalService.getGuestUser(
			_company.getCompanyId());

		String password1 = RandomTestUtil.randomString(
			FIPSModeValidator.PASSWORDS_MIN_LENGTH);

		User user1 = _addUser(password1, false);

		String password2 = RandomTestUtil.randomString(
			FIPSModeValidator.PASSWORDS_MIN_LENGTH);

		User user2 = _addUser("{NONE}" + password2, true);

		String password3 = RandomTestUtil.randomString(
			FIPSModeValidator.PASSWORDS_MIN_LENGTH - 1);

		User user3 = _addUser(password3, false);

		PasswordTracker passwordTracker1 = _addPasswordTracker(
			"{NONE}" + RandomTestUtil.randomString(), user1);
		PasswordTracker passwordTracker2 = _addPasswordTracker(
			PasswordEncryptorUtil.encrypt(
				RandomTestUtil.randomString(
					FIPSModeValidator.PASSWORDS_MIN_LENGTH)),
			user1);

		UnsafeConsumer<Long, Exception> unsafeConsumer =
			_schedulerJobConfiguration.getCompanyJobExecutorUnsafeConsumer();

		unsafeConsumer.accept(_company.getCompanyId());

		_assertPassword(Authenticator.SUCCESS, password1, user1);
		_assertPassword(Authenticator.SUCCESS, password2, user2);
		_assertPassword(Authenticator.FAILURE, password3, user3);

		User updatedGuestUser = _userLocalService.getUser(
			guestUser.getUserId());

		Assert.assertEquals(
			guestUser.getPassword(), updatedGuestUser.getPassword());
		Assert.assertFalse(updatedGuestUser.isPasswordEncrypted());

		Assert.assertNull(
			_passwordTrackerLocalService.fetchPasswordTracker(
				passwordTracker1.getPasswordTrackerId()));
		Assert.assertNotNull(
			_passwordTrackerLocalService.fetchPasswordTracker(
				passwordTracker2.getPasswordTrackerId()));

		List<JSONObject> jsonObjects =
			FIPSTestUtil.getAuditLogFieldsJSONObjects(
				_company.getCompanyId(), "plaintext-passwords-hashed");

		Assert.assertEquals(jsonObjects.toString(), 1, jsonObjects.size());

		JSONObject jsonObject = jsonObjects.get(0);

		Assert.assertEquals(
			1, jsonObject.getLong("deleted-password-trackers-count"));
		Assert.assertEquals(2, jsonObject.getLong("hashed-passwords-count"));
		Assert.assertEquals(1, jsonObject.getLong("replaced-passwords-count"));

		unsafeConsumer.accept(_company.getCompanyId());

		jsonObjects = FIPSTestUtil.getAuditLogFieldsJSONObjects(
			_company.getCompanyId(), "plaintext-passwords-hashed");

		Assert.assertEquals(jsonObjects.toString(), 1, jsonObjects.size());

		Assert.assertEquals(
			_disabledComponentNames.toString(), 0,
			_disabledComponentNames.size());
	}

	@Test
	public void testGetJobExecutorUnsafeRunnable() throws Exception {
		String password = RandomTestUtil.randomString(
			FIPSModeValidator.PASSWORDS_MIN_LENGTH);

		User user = _addUser(password, false);

		UnsafeRunnable<Exception> unsafeRunnable =
			_schedulerJobConfiguration.getJobExecutorUnsafeRunnable();

		try (SafeCloseable safeCloseable = CompanyThreadLocal.lock(
				_company.getCompanyId())) {

			unsafeRunnable.run();

			_assertPassword(Authenticator.SUCCESS, password, user);

			Assert.assertEquals(
				_disabledComponentNames.toString(), 0,
				_disabledComponentNames.size());

			unsafeRunnable.run();
		}

		Class<?> clazz = _schedulerJobConfiguration.getClass();

		Assert.assertEquals(
			Collections.singletonList(clazz.getName()),
			_disabledComponentNames);
	}

	private PasswordTracker _addPasswordTracker(String password, User user) {
		PasswordTracker passwordTracker =
			_passwordTrackerLocalService.createPasswordTracker(
				RandomTestUtil.nextLong());

		passwordTracker.setCompanyId(user.getCompanyId());
		passwordTracker.setUserId(user.getUserId());
		passwordTracker.setCreateDate(new Date());
		passwordTracker.setPassword(password);

		return _passwordTrackerLocalService.addPasswordTracker(passwordTracker);
	}

	private User _addUser(String password, boolean passwordEncrypted)
		throws Exception {

		User user = UserTestUtil.addUser(_company);

		user.setPassword(password);
		user.setPasswordEncrypted(passwordEncrypted);

		return _userLocalService.updateUser(user);
	}

	private void _assertPassword(int authResult, String password, User user)
		throws Exception {

		user = _userLocalService.getUser(user.getUserId());

		Assert.assertTrue(user.isPasswordEncrypted());
		Assert.assertFalse(StringUtil.startsWith(user.getPassword(), "{NONE}"));

		Assert.assertEquals(
			authResult,
			_userLocalService.authenticateByUserId(
				user.getCompanyId(), user.getUserId(), password,
				Collections.emptyMap(), Collections.emptyMap(), null));
	}

	private AutoCloseable _autoCloseable;

	@DeleteAfterTestRun
	private Company _company;

	@Inject
	private CompanyLocalService _companyLocalService;

	private final List<String> _disabledComponentNames = new ArrayList<>();

	@Inject
	private PasswordTrackerLocalService _passwordTrackerLocalService;

	private SafeCloseable _safeCloseable;
	private SchedulerJobConfiguration _schedulerJobConfiguration;

	@Inject
	private UserLocalService _userLocalService;

}