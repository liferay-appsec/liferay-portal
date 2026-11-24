/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.audit.web.internal;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.security.audit.storage.service.AuditEventLocalService;

/**
 * @author Regisson Aguiar
 */
public class AuditAccountEntryUtil {

	public static long[] getAdministeredAccountEntryIds(
			PermissionChecker permissionChecker)
		throws PortalException {

		if (permissionChecker.isCompanyAdmin()) {
			return null;
		}

		if (!FeatureFlagManagerUtil.isEnabled(
				permissionChecker.getCompanyId(), "LPD-113659")) {

			return new long[0];
		}

		AuditEventLocalService auditEventLocalService =
			_auditEventLocalServiceSnapshot.get();

		return auditEventLocalService.getAdministeredAccountEntryIds(
			permissionChecker.getCompanyId(), permissionChecker.getUserId());
	}

	private static final Snapshot<AuditEventLocalService>
		_auditEventLocalServiceSnapshot = new Snapshot<>(
			AuditAccountEntryUtil.class, AuditEventLocalService.class);

}