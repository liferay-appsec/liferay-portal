/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.oauth2.provider.rest.internal.endpoint.dynamic.registration;

import com.liferay.oauth2.provider.model.OAuth2Application;
import com.liferay.oauth2.provider.model.OAuth2Authorization;
import com.liferay.oauth2.provider.service.OAuth2ApplicationLocalService;
import com.liferay.oauth2.provider.service.OAuth2AuthorizationLocalService;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import jakarta.ws.rs.NotAuthorizedException;

import org.apache.cxf.rs.security.oauth2.common.Client;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Caio Farias
 */
public class LiferayDynamicRegistrationServiceTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testCheckRegistrationAccessToken() {
		LiferayDynamicRegistrationService liferayDynamicRegistrationService =
			new LiferayDynamicRegistrationService();

		OAuth2AuthorizationLocalService oAuth2AuthorizationLocalService =
			Mockito.mock(OAuth2AuthorizationLocalService.class);

		OAuth2Authorization oAuth2Authorization = Mockito.mock(
			OAuth2Authorization.class);

		long oAuth2ApplicationId = RandomTestUtil.randomLong();

		Mockito.when(
			oAuth2Authorization.getOAuth2ApplicationId()
		).thenReturn(
			oAuth2ApplicationId
		);

		String accessToken = RandomTestUtil.randomString();

		Mockito.when(
			oAuth2AuthorizationLocalService.
				fetchOAuth2AuthorizationByAccessTokenContent(accessToken)
		).thenReturn(
			oAuth2Authorization
		);

		liferayDynamicRegistrationService.setOAuth2AuthorizationLocalService(
			oAuth2AuthorizationLocalService);

		OAuth2ApplicationLocalService oAuth2ApplicationLocalService =
			Mockito.mock(OAuth2ApplicationLocalService.class);

		OAuth2Application oAuth2Application = Mockito.mock(
			OAuth2Application.class);

		String clientId = RandomTestUtil.randomString();

		Mockito.when(
			oAuth2Application.getClientId()
		).thenReturn(
			clientId
		);

		Mockito.when(
			oAuth2ApplicationLocalService.fetchOAuth2Application(
				oAuth2ApplicationId)
		).thenReturn(
			oAuth2Application
		);

		liferayDynamicRegistrationService.setOAuth2ApplicationLocalService(
			oAuth2ApplicationLocalService);

		Client client = new Client(clientId, null, true);

		liferayDynamicRegistrationService.checkRegistrationAccessToken(
			client, accessToken);

		Assert.assertThrows(
			NotAuthorizedException.class,
			() ->
				liferayDynamicRegistrationService.checkRegistrationAccessToken(
					client, RandomTestUtil.randomString()));

		Client otherClient = new Client(
			RandomTestUtil.randomString(), null, true);

		Assert.assertThrows(
			NotAuthorizedException.class,
			() ->
				liferayDynamicRegistrationService.checkRegistrationAccessToken(
					otherClient, accessToken));

		Mockito.when(
			oAuth2ApplicationLocalService.fetchOAuth2Application(
				oAuth2ApplicationId)
		).thenReturn(
			null
		);

		Assert.assertThrows(
			NotAuthorizedException.class,
			() ->
				liferayDynamicRegistrationService.checkRegistrationAccessToken(
					client, accessToken));
	}

}