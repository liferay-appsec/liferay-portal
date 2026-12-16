/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.digital.signature.web.internal.display.context;

import com.liferay.digital.signature.configuration.DigitalSignatureConfiguration;
import com.liferay.digital.signature.configuration.DigitalSignatureConfigurationUtil;
import com.liferay.digital.signature.model.DSRequest;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.settings.CompanyServiceSettingsLocator;
import com.liferay.portal.kernel.settings.GroupServiceSettingsLocator;
import com.liferay.portal.kernel.settings.SettingsLocator;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderResponse;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.security.key.KeyReference;
import com.liferay.portal.security.key.KeyReferenceUtil;
import com.liferay.portal.security.key.secret.SecretContext;
import com.liferay.portal.security.key.secret.SecretResolver;
import com.liferay.portal.security.key.secret.SecretResolverUtil;
import com.liferay.portal.security.key.secret.SettingsSecretContext;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.util.Map;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * @author Caio Farias
 */
public class SignDSRequestDisplayContextTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testGetProps() throws Exception {
		GroupLocalService groupLocalService = Mockito.mock(
			GroupLocalService.class);

		_testGetProps(
			groupLocalService, groupLocalService,
			new GroupServiceSettingsLocator(
				RandomTestUtil.randomLong(), RandomTestUtil.randomString()));
		_testGetProps(
			null, groupLocalService,
			new CompanyServiceSettingsLocator(
				RandomTestUtil.randomLong(), RandomTestUtil.randomString()));
	}

	private void _testGetProps(
			GroupLocalService expectedGroupLocalService,
			GroupLocalService groupLocalService,
			SettingsLocator settingsLocator)
		throws Exception {

		DigitalSignatureConfiguration digitalSignatureConfiguration =
			Mockito.mock(DigitalSignatureConfiguration.class);

		String keyReferenceString = KeyReferenceUtil.toKeyReferenceString(
			new KeyReference(
				RandomTestUtil.randomString(), RandomTestUtil.randomString(),
				KeyReference.Type.SECRET));

		Mockito.when(
			digitalSignatureConfiguration.integrationKey()
		).thenReturn(
			keyReferenceString
		);

		DSRequest dsRequest = Mockito.mock(DSRequest.class);

		long siteGroupId = RandomTestUtil.randomLong();

		Mockito.when(
			dsRequest.getSiteGroupId()
		).thenReturn(
			siteGroupId
		);

		MockLiferayPortletRenderRequest mockLiferayPortletRenderRequest =
			new MockLiferayPortletRenderRequest();

		ThemeDisplay themeDisplay = Mockito.mock(ThemeDisplay.class);

		long companyId = RandomTestUtil.randomLong();

		Mockito.when(
			themeDisplay.getCompanyId()
		).thenReturn(
			companyId
		);

		mockLiferayPortletRenderRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		SecretResolver secretResolver = Mockito.mock(SecretResolver.class);

		String integrationKey = RandomTestUtil.randomString();

		Mockito.when(
			secretResolver.resolve(
				Mockito.eq(companyId), Mockito.any(SecretContext.class),
				Mockito.eq(keyReferenceString))
		).thenReturn(
			integrationKey
		);

		try (AutoCloseable autoCloseable =
				ReflectionTestUtil.setFieldValueWithAutoCloseable(
					SecretResolverUtil.class, "_secretResolverSnapshot",
					new Snapshot<SecretResolver>(
						SecretResolverUtil.class, SecretResolver.class) {

						@Override
						public SecretResolver get() {
							return secretResolver;
						}

					})) {

			try (MockedStatic<DigitalSignatureConfigurationUtil>
					digitalSignatureConfigurationUtilMockedStatic =
						Mockito.mockStatic(
							DigitalSignatureConfigurationUtil.class)) {

				digitalSignatureConfigurationUtilMockedStatic.when(
					() -> DigitalSignatureConfigurationUtil.getSettingsLocator(
						companyId, siteGroupId)
				).thenReturn(
					settingsLocator
				);

				SignDSRequestDisplayContext signDSRequestDisplayContext =
					new SignDSRequestDisplayContext(
						digitalSignatureConfiguration, dsRequest,
						groupLocalService, Mockito.mock(Portal.class),
						RandomTestUtil.randomString(),
						mockLiferayPortletRenderRequest,
						new MockLiferayPortletRenderResponse());

				Map<String, Object> props =
					signDSRequestDisplayContext.getProps();

				Assert.assertEquals(
					integrationKey, props.get("integrationKey"));
			}
		}

		ArgumentCaptor<SecretContext> argumentCaptor = ArgumentCaptor.forClass(
			SecretContext.class);

		Mockito.verify(
			secretResolver
		).resolve(
			Mockito.eq(companyId), argumentCaptor.capture(),
			Mockito.eq(keyReferenceString)
		);

		SettingsSecretContext settingsSecretContext =
			(SettingsSecretContext)argumentCaptor.getValue();

		Assert.assertSame(
			expectedGroupLocalService,
			settingsSecretContext.getGroupLocalService());
		Assert.assertEquals("integrationKey", settingsSecretContext.getKey());
		Assert.assertSame(
			settingsLocator, settingsSecretContext.getSettingsLocator());
	}

}