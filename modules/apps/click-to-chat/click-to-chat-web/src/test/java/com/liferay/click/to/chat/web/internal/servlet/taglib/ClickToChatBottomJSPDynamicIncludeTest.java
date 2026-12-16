/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.click.to.chat.web.internal.servlet.taglib;

import com.liferay.click.to.chat.web.internal.configuration.ClickToChatConfiguration;
import com.liferay.click.to.chat.web.internal.configuration.ClickToChatConfigurationUtil;
import com.liferay.click.to.chat.web.internal.constants.ClickToChatWebKeys;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.settings.CompanyServiceSettingsLocator;
import com.liferay.portal.kernel.settings.GroupServiceSettingsLocator;
import com.liferay.portal.kernel.settings.SettingsLocator;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.security.key.secret.SecretContext;
import com.liferay.portal.security.key.secret.SecretResolver;
import com.liferay.portal.security.key.secret.SettingsSecretContext;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import jakarta.servlet.ServletContext;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;

/**
 * @author Caio Farias
 */
public class ClickToChatBottomJSPDynamicIncludeTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testInclude() throws Exception {
		GroupLocalService groupLocalService = Mockito.mock(
			GroupLocalService.class);

		_testInclude(
			groupLocalService, groupLocalService,
			new GroupServiceSettingsLocator(
				RandomTestUtil.randomLong(), RandomTestUtil.randomString()));
		_testInclude(
			null, groupLocalService,
			new CompanyServiceSettingsLocator(
				RandomTestUtil.randomLong(), RandomTestUtil.randomString()));
	}

	private void _testInclude(
			GroupLocalService expectedGroupLocalService,
			GroupLocalService groupLocalService,
			SettingsLocator settingsLocator)
		throws Exception {

		ClickToChatBottomJSPDynamicInclude clickToChatBottomJSPDynamicInclude =
			new ClickToChatBottomJSPDynamicInclude() {

				@Override
				protected ServletContext getServletContext() {
					return new MockServletContext();
				}

			};

		ReflectionTestUtil.setFieldValue(
			clickToChatBottomJSPDynamicInclude, "_groupLocalService",
			groupLocalService);

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		ThemeDisplay themeDisplay = Mockito.mock(ThemeDisplay.class);

		Group group = Mockito.mock(Group.class);

		long companyId = RandomTestUtil.randomLong();

		Mockito.when(
			themeDisplay.getCompanyId()
		).thenReturn(
			companyId
		);

		Mockito.when(
			themeDisplay.getScopeGroup()
		).thenReturn(
			group
		);

		long siteGroupId = RandomTestUtil.randomLong();

		Mockito.when(
			themeDisplay.getSiteGroupId()
		).thenReturn(
			siteGroupId
		);

		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		SecretResolver secretResolver = Mockito.mock(SecretResolver.class);

		String chatProviderSecretKey = RandomTestUtil.randomString();
		String resolvedChatProviderSecretKey = RandomTestUtil.randomString();

		Mockito.when(
			secretResolver.resolve(
				Mockito.eq(companyId), Mockito.any(SecretContext.class),
				Mockito.eq(chatProviderSecretKey))
		).thenReturn(
			resolvedChatProviderSecretKey
		);

		ReflectionTestUtil.setFieldValue(
			clickToChatBottomJSPDynamicInclude, "_secretResolver",
			secretResolver);

		try (MockedStatic<ClickToChatConfigurationUtil>
				clickToChatConfigurationUtilMockedStatic = Mockito.mockStatic(
					ClickToChatConfigurationUtil.class)) {

			ClickToChatConfiguration clickToChatConfiguration = Mockito.mock(
				ClickToChatConfiguration.class);

			Mockito.when(
				clickToChatConfiguration.chatProviderAccountId()
			).thenReturn(
				RandomTestUtil.randomString()
			);

			Mockito.when(
				clickToChatConfiguration.chatProviderId()
			).thenReturn(
				RandomTestUtil.randomString()
			);

			Mockito.when(
				clickToChatConfiguration.chatProviderSecretKey()
			).thenReturn(
				chatProviderSecretKey
			);

			Mockito.when(
				clickToChatConfiguration.enabled()
			).thenReturn(
				true
			);

			Mockito.when(
				clickToChatConfiguration.guestUsersAllowed()
			).thenReturn(
				true
			);

			clickToChatConfigurationUtilMockedStatic.when(
				() -> ClickToChatConfigurationUtil.getClickToChatConfiguration(
					companyId, siteGroupId)
			).thenReturn(
				clickToChatConfiguration
			);

			clickToChatConfigurationUtilMockedStatic.when(
				() -> ClickToChatConfigurationUtil.getSettingsLocator(
					companyId, siteGroupId)
			).thenReturn(
				settingsLocator
			);

			clickToChatBottomJSPDynamicInclude.include(
				mockHttpServletRequest, new MockHttpServletResponse(),
				RandomTestUtil.randomString());
		}

		Assert.assertEquals(
			resolvedChatProviderSecretKey,
			mockHttpServletRequest.getAttribute(
				ClickToChatWebKeys.CLICK_TO_CHAT_CHAT_PROVIDER_SECRET_KEY));

		ArgumentCaptor<SecretContext> argumentCaptor = ArgumentCaptor.forClass(
			SecretContext.class);

		Mockito.verify(
			secretResolver
		).resolve(
			Mockito.eq(companyId), argumentCaptor.capture(),
			Mockito.eq(chatProviderSecretKey)
		);

		SettingsSecretContext settingsSecretContext =
			(SettingsSecretContext)argumentCaptor.getValue();

		Assert.assertSame(
			expectedGroupLocalService,
			settingsSecretContext.getGroupLocalService());
		Assert.assertEquals(
			"chatProviderSecretKey", settingsSecretContext.getKey());
		Assert.assertSame(
			settingsLocator, settingsSecretContext.getSettingsLocator());
	}

}