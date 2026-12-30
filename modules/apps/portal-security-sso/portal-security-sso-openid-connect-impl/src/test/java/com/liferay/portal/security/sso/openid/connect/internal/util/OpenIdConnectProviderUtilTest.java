/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.sso.openid.connect.internal.util;

import com.liferay.oauth.client.persistence.model.OAuthClientEntry;
import com.liferay.oauth.client.persistence.service.OAuthClientEntryLocalService;
import com.liferay.portal.json.JSONFactoryImpl;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.CompanyConstants;
import com.liferay.portal.kernel.test.util.FIPSModeTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.DigesterUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.security.MessageDigest;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Lucas Miranda
 */
public class OpenIdConnectProviderUtilTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() {
		JSONFactoryUtil jsonFactoryUtil = new JSONFactoryUtil();

		jsonFactoryUtil.setJSONFactory(new JSONFactoryImpl());
	}

	@Test
	public void testGenerateLocalWellKnownURI() throws Exception {
		FIPSModeTestUtil.assertAlgorithmSwitch(
			DigesterUtil.MD5, MessageDigest.class, DigesterUtil.SHA_256,
			MessageDigest::getInstance,
			() -> OpenIdConnectProviderUtil.generateLocalWellKnownURI(
				"https://" + RandomTestUtil.randomString(),
				RandomTestUtil.randomString()));
	}

	@Test
	public void testGetOAuthClientEntryId() throws Exception {
		_testGetOAuthClientEntryId(0, "test");
		_testGetOAuthClientEntryId(0, "test", "Client to other");
		_testGetOAuthClientEntryId(0, "test", (String)null);
		_testGetOAuthClientEntryId(1, "example_client", "example_client");
		_testGetOAuthClientEntryId(1, "oidc", "oidc");
		_testGetOAuthClientEntryId(1, "test", "Client to test", "test");
		_testGetOAuthClientEntryId(2, "test", "oidc", "Client to test");
		_testGetOAuthClientEntryId(2, "test", "test", "Client to test");
		_testGetOAuthClientEntryId(2, "test", null, "Client to test");

		OAuthClientEntry oAuthClientEntry = _mockOAuthClientEntry(
			"Client to test", 1);

		Mockito.when(
			_oAuthClientEntryLocalService.getCompanyOAuthClientEntries(
				CompanyConstants.SYSTEM)
		).thenReturn(
			Collections.singletonList(oAuthClientEntry)
		);

		Assert.assertEquals(
			1,
			OpenIdConnectProviderUtil.getOAuthClientEntryId(
				RandomTestUtil.randomLong(), "test",
				_oAuthClientEntryLocalService));
	}

	private OAuthClientEntry _mockOAuthClientEntry(
		String clientName, long oAuthClientEntryId) {

		OAuthClientEntry oAuthClientEntry = Mockito.mock(
			OAuthClientEntry.class);

		Mockito.when(
			oAuthClientEntry.getInfoJSON()
		).thenReturn(
			JSONUtil.put(
				"client_name", clientName
			).toString()
		);

		Mockito.when(
			oAuthClientEntry.getOAuthClientEntryId()
		).thenReturn(
			oAuthClientEntryId
		);

		return oAuthClientEntry;
	}

	private void _testGetOAuthClientEntryId(
			long expectedOAuthClientEntryId, String providerName,
			String... clientNames)
		throws Exception {

		OAuthClientEntry[] oAuthClientEntries =
			new OAuthClientEntry[clientNames.length];

		for (int i = 0; i < clientNames.length; i++) {
			oAuthClientEntries[i] = _mockOAuthClientEntry(
				clientNames[i], i + 1);
		}

		Mockito.when(
			_oAuthClientEntryLocalService.getCompanyOAuthClientEntries(
				_COMPANY_ID)
		).thenReturn(
			Arrays.asList(oAuthClientEntries)
		);

		Assert.assertEquals(
			expectedOAuthClientEntryId,
			OpenIdConnectProviderUtil.getOAuthClientEntryId(
				_COMPANY_ID, providerName, _oAuthClientEntryLocalService));
	}

	private static final long _COMPANY_ID = RandomTestUtil.randomLong();

	private final OAuthClientEntryLocalService _oAuthClientEntryLocalService =
		Mockito.mock(OAuthClientEntryLocalService.class);

}