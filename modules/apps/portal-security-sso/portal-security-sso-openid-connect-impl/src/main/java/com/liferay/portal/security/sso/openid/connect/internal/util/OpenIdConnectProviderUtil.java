/**
 * SPDX-FileCopyrightText: (c) 2023 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.sso.openid.connect.internal.util;

import com.liferay.oauth.client.persistence.model.OAuthClientEntry;
import com.liferay.oauth.client.persistence.service.OAuthClientEntryLocalService;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.json.JSONException;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.CompanyConstants;
import com.liferay.portal.kernel.util.Base64;
import com.liferay.portal.kernel.util.DigesterUtil;
import com.liferay.portal.kernel.util.PropsValues;

import java.net.URI;

import java.security.MessageDigest;

import java.util.List;
import java.util.Objects;

/**
 * @author Renan Vasconcelos
 */
public class OpenIdConnectProviderUtil {

	public static String generateLocalWellKnownURI(
			String issuer, String tokenEndpoint)
		throws Exception {

		URI issuerURI = URI.create(issuer);
		MessageDigest messageDigest = MessageDigest.getInstance(
			PropsValues.FIPS_ENABLED ? DigesterUtil.SHA_256 : DigesterUtil.MD5);

		return StringBundler.concat(
			issuerURI.getScheme(), "://", issuerURI.getAuthority(),
			"/.well-known/openid-configuration", issuerURI.getPath(), '/',
			Base64.encodeToURL(messageDigest.digest(tokenEndpoint.getBytes())),
			"/local");
	}

	public static long getOAuthClientEntryId(
			long companyId, String providerName,
			OAuthClientEntryLocalService oAuthClientEntryLocalService)
		throws JSONException {

		long oAuthClientEntryId = 0;

		List<OAuthClientEntry> oAuthClientEntries =
			oAuthClientEntryLocalService.getCompanyOAuthClientEntries(
				companyId);

		if (oAuthClientEntries.isEmpty()) {
			oAuthClientEntries =
				oAuthClientEntryLocalService.getCompanyOAuthClientEntries(
					CompanyConstants.SYSTEM);
		}

		long generatedOAuthClientEntryId = 0;

		for (OAuthClientEntry oAuthClientEntry : oAuthClientEntries) {
			String clientName = _getClientName(oAuthClientEntry);

			if (Objects.equals(clientName, "Client to " + providerName)) {
				generatedOAuthClientEntryId =
					oAuthClientEntry.getOAuthClientEntryId();
			}
			else if (Objects.equals(clientName, providerName)) {
				oAuthClientEntryId = oAuthClientEntry.getOAuthClientEntryId();
			}
		}

		if (generatedOAuthClientEntryId > 0) {
			return generatedOAuthClientEntryId;
		}

		return oAuthClientEntryId;
	}

	private static String _getClientName(OAuthClientEntry oAuthClientEntry)
		throws JSONException {

		JSONObject jsonObject = JSONFactoryUtil.createJSONObject(
			oAuthClientEntry.getInfoJSON());

		return jsonObject.getString("client_name", null);
	}

}