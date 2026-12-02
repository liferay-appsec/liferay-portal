/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.fips.internal.instance.lifecycle;

import com.liferay.expando.kernel.model.ExpandoColumnConstants;
import com.liferay.expando.kernel.model.ExpandoTable;
import com.liferay.expando.kernel.service.ExpandoColumnLocalService;
import com.liferay.expando.kernel.service.ExpandoTableLocalService;
import com.liferay.portal.instance.lifecycle.BasePortalInstanceLifecycleListener;
import com.liferay.portal.instance.lifecycle.EveryNodeEveryStartup;
import com.liferay.portal.instance.lifecycle.PortalInstanceLifecycleListener;
import com.liferay.portal.kernel.dao.orm.ActionableDynamicQuery;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.Property;
import com.liferay.portal.kernel.dao.orm.PropertyFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.RememberMeToken;
import com.liferay.portal.kernel.model.Ticket;
import com.liferay.portal.kernel.model.TicketConstants;
import com.liferay.portal.kernel.security.fips.FIPSApplicationStateMachineUtil;
import com.liferay.portal.kernel.security.fips.FIPSAuditEvent;
import com.liferay.portal.kernel.security.fips.FIPSAuditUtil;
import com.liferay.portal.kernel.service.RememberMeTokenLocalService;
import com.liferay.portal.kernel.service.TicketLocalService;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionCommitCallbackUtil;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Manuele Castro
 */
@Component(enabled = false, service = PortalInstanceLifecycleListener.class)
public class FIPSCleanUpPortalInstanceLifecycleListener
	extends BasePortalInstanceLifecycleListener
	implements EveryNodeEveryStartup {

	@Override
	public void portalInstanceRegistered(Company company) throws Exception {

		// Run after the registration commits, so the cleanup never waits on
		// locks that other listeners hold and a failure rolls back only the
		// cleanup

		TransactionCommitCallbackUtil.registerCallback(
			() -> {
				try {
					_deleteSignInTokens(company.getCompanyId());
				}
				catch (Throwable throwable) {
					FIPSApplicationStateMachineUtil.error("Cleanup", throwable);
				}

				return null;
			});
	}

	private void _addExpandoColumn(long companyId) throws PortalException {
		ExpandoTable expandoTable = _expandoTableLocalService.fetchDefaultTable(
			companyId, Company.class.getName());

		if (expandoTable == null) {
			expandoTable = _expandoTableLocalService.addDefaultTable(
				companyId, Company.class.getName());
		}

		_expandoColumnLocalService.addColumn(
			expandoTable.getTableId(), _EXPANDO_COLUMN_NAME,
			ExpandoColumnConstants.BOOLEAN);
	}

	private long _deleteRememberMeTokens(long companyId)
		throws PortalException {

		ActionableDynamicQuery actionableDynamicQuery =
			_rememberMeTokenLocalService.getActionableDynamicQuery();

		actionableDynamicQuery.setCompanyId(companyId);
		actionableDynamicQuery.setPerformActionMethod(
			(RememberMeToken rememberMeToken) ->
				_rememberMeTokenLocalService.deleteRememberMeToken(
					rememberMeToken));

		long rememberMeTokensCount = actionableDynamicQuery.performCount();

		actionableDynamicQuery.performActions();

		return rememberMeTokensCount;
	}

	private void _deleteSignInTokens(long companyId) throws Throwable {
		if (_hasExpandoColumn(companyId)) {
			return;
		}

		FIPSAuditEvent fipsAuditEvent = new FIPSAuditEvent(
			"sign-in-tokens-deleted", FIPSAuditEvent.Severity.INFO);

		fipsAuditEvent.put("company-id", companyId);

		try {
			TransactionInvokerUtil.invoke(
				_transactionConfig,
				() -> {
					fipsAuditEvent.put(
						"deleted-remember-me-tokens-count",
						_deleteRememberMeTokens(companyId));
					fipsAuditEvent.put(
						"deleted-tickets-count", _deleteTickets(companyId));

					_addExpandoColumn(companyId);

					return null;
				});
		}
		catch (Throwable throwable) {
			if (_hasExpandoColumn(companyId)) {

				// Another node deleted them and added the column first

				return;
			}

			throw throwable;
		}

		FIPSAuditUtil.write(fipsAuditEvent);
	}

	private long _deleteTickets(long companyId) throws PortalException {
		ActionableDynamicQuery actionableDynamicQuery =
			_ticketLocalService.getActionableDynamicQuery();

		actionableDynamicQuery.setAddCriteriaMethod(
			dynamicQuery -> {
				Property typeProperty = PropertyFactoryUtil.forName("type");

				dynamicQuery.add(
					typeProperty.in(
						new int[] {
							TicketConstants.TYPE_IMPERSONATE,
							TicketConstants.TYPE_ON_DEMAND_ADMIN_LOGIN,
							TicketConstants.TYPE_ON_DEMAND_USER_LOGIN,
							TicketConstants.TYPE_PASSWORD
						}));
			});
		actionableDynamicQuery.setCompanyId(companyId);
		actionableDynamicQuery.setPerformActionMethod(
			(Ticket ticket) -> _ticketLocalService.deleteTicket(ticket));

		long ticketsCount = actionableDynamicQuery.performCount();

		actionableDynamicQuery.performActions();

		return ticketsCount;
	}

	private boolean _hasExpandoColumn(long companyId) {

		// Query the database rather than the finder cache, which may not know
		// yet about a column that another node just added

		DynamicQuery dynamicQuery = _expandoColumnLocalService.dynamicQuery();

		dynamicQuery.add(RestrictionsFactoryUtil.eq("companyId", companyId));
		dynamicQuery.add(
			RestrictionsFactoryUtil.eq("name", _EXPANDO_COLUMN_NAME));

		if (_expandoColumnLocalService.dynamicQueryCount(dynamicQuery) > 0) {
			return true;
		}

		return false;
	}

	private static final String _EXPANDO_COLUMN_NAME =
		"fipsSignInTokensDeleted";

	private static final TransactionConfig _transactionConfig =
		TransactionConfig.Factory.create(
			Propagation.REQUIRED, new Class<?>[] {Exception.class});

	@Reference
	private ExpandoColumnLocalService _expandoColumnLocalService;

	@Reference
	private ExpandoTableLocalService _expandoTableLocalService;

	@Reference
	private RememberMeTokenLocalService _rememberMeTokenLocalService;

	@Reference
	private TicketLocalService _ticketLocalService;

}