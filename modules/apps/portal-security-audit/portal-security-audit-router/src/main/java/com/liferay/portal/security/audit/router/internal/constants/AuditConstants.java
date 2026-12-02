/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.audit.router.internal.constants;

import com.liferay.portal.kernel.util.SetUtil;

import java.util.Set;

/**
 * @author Brian Greenwald
 * @author Prathima Shreenath
 */
public class AuditConstants {

	public static final String EVENT_TYPES = "eventTypes";

	public static final Set<String> baselineFieldNames = SetUtil.fromArray(
		"accountEntryId", "action", "additionalInfo", "auditEventId",
		"className", "classPK", "clientHost", "clientIP", "companyId",
		"contextName", "correlationId", "createDate", "eventType",
		"featureContext", "groupId", "httpMethod", "impersonated",
		"impersonatedUserEmailAddress", "impersonatedUserId",
		"impersonatedUserName", "message", "objectName", "requestId",
		"requestIdGenerated", "resourceAction", "resourceType", "roles",
		"serverName", "serverPort", "sessionID", "sessionId", "timestamp",
		"userAccountEntryIds", "userAgent", "userEmailAddress", "userId",
		"userLogin", "userName", "xRequestId");

}