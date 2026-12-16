/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.digital.signature.internal.web.cache;

import com.liferay.portal.kernel.model.CompanyConstants;
import com.liferay.portal.kernel.module.service.Snapshot;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.settings.CompanyServiceSettingsLocator;
import com.liferay.portal.kernel.settings.GroupServiceSettingsLocator;
import com.liferay.portal.kernel.settings.SettingsLocator;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.webcache.WebCachePoolUtil;
import com.liferay.portal.security.key.KeyReference;
import com.liferay.portal.security.key.KeyReferenceUtil;
import com.liferay.portal.security.key.secret.SecretContext;
import com.liferay.portal.security.key.secret.SecretResolver;
import com.liferay.portal.security.key.secret.SecretResolverUtil;
import com.liferay.portal.security.key.secret.SettingsSecretContext;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.util.Objects;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * @author Shuyang Zhou
 */
public class DSAccessTokenWebCacheItemTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testGet() throws Exception {
		SecretResolver secretResolver = Mockito.mock(SecretResolver.class);

		Mockito.when(
			secretResolver.resolve(
				Mockito.anyLong(), Mockito.any(SecretContext.class),
				Mockito.anyString())
		).thenReturn(
			RandomTestUtil.randomString()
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

			try (MockedStatic<WebCachePoolUtil> webCachePoolUtilMockedStatic =
					Mockito.mockStatic(WebCachePoolUtil.class)) {

				GroupLocalService groupLocalService = Mockito.mock(
					GroupLocalService.class);

				_testGet(
					groupLocalService, groupLocalService, secretResolver,
					new GroupServiceSettingsLocator(
						RandomTestUtil.randomLong(),
						RandomTestUtil.randomString()));
				_testGet(
					null, groupLocalService, secretResolver,
					new CompanyServiceSettingsLocator(
						RandomTestUtil.randomLong(),
						RandomTestUtil.randomString()));
			}
		}
	}

	@Test
	public void testGetPEMDoubleEscapedLineBreaks() {
		Assert.assertEquals(
			_PEM,
			_getPEM(
				"-----BEGIN RSA PRIVATE KEY-----\\\\nAAAABBBBCCCC\\\\n" +
					"DDDDEEEEFFFF\\\\n-----END RSA PRIVATE KEY-----"));
	}

	@Test
	public void testGetPEMEscapedLineBreaks() {
		Assert.assertEquals(
			_PEM,
			_getPEM(
				"-----BEGIN RSA PRIVATE KEY-----\\nAAAABBBBCCCC\\n" +
					"DDDDEEEEFFFF\\n-----END RSA PRIVATE KEY-----"));
	}

	@Test
	public void testGetPEMGluedBeginMarker() {
		Assert.assertEquals(
			_PEM,
			_getPEM(
				"-----BEGIN RSA PRIVATE KEY-----AAAABBBBCCCC\n" +
					"DDDDEEEEFFFF\n-----END RSA PRIVATE KEY-----"));
	}

	@Test
	public void testGetPEMIsUnchanged() {
		Assert.assertEquals(_PEM, _getPEM(_PEM));
	}

	@Test
	public void testGetPEMNullKey() {
		Assert.assertEquals("", _getPEM(null));
	}

	private String _getPEM(String rsaPrivateKey) {
		DSAccessTokenWebCacheItem dsAccessTokenWebCacheItem =
			new DSAccessTokenWebCacheItem(
				"https://" + RandomTestUtil.randomString(), "api-username",
				CompanyConstants.SYSTEM, "sandbox",
				Mockito.mock(GroupLocalService.class), "integration-key",
				rsaPrivateKey,
				new GroupServiceSettingsLocator(
					RandomTestUtil.randomLong(),
					RandomTestUtil.randomString()));

		byte[] rsaPrivateKeyBytes = ReflectionTestUtil.getFieldValue(
			dsAccessTokenWebCacheItem, "_rsaPrivateKeyBytes");

		return new String(rsaPrivateKeyBytes);
	}

	private String _getRandomKeyReferenceString() {
		return KeyReferenceUtil.toKeyReferenceString(
			new KeyReference(
				RandomTestUtil.randomString(), RandomTestUtil.randomString(),
				KeyReference.Type.SECRET));
	}

	private void _testGet(
		GroupLocalService expectedGroupLocalService,
		GroupLocalService groupLocalService, SecretResolver secretResolver,
		SettingsLocator settingsLocator) {

		long companyId = RandomTestUtil.randomLong();
		String integrationKey = _getRandomKeyReferenceString();
		String rsaPrivateKey = _getRandomKeyReferenceString();

		DSAccessTokenWebCacheItem.get(
			RandomTestUtil.randomString(), RandomTestUtil.randomString(),
			companyId, RandomTestUtil.randomString(), groupLocalService,
			integrationKey, rsaPrivateKey, settingsLocator);

		_verifyResolve(
			companyId, expectedGroupLocalService, "integrationKey",
			secretResolver, settingsLocator, integrationKey);
		_verifyResolve(
			companyId, expectedGroupLocalService, "rsaPrivateKey",
			secretResolver, settingsLocator, rsaPrivateKey);
	}

	private void _verifyResolve(
		long companyId, GroupLocalService groupLocalService, String key,
		SecretResolver secretResolver, SettingsLocator settingsLocator,
		String value) {

		Mockito.verify(
			secretResolver
		).resolve(
			Mockito.eq(companyId),
			Mockito.argThat(
				(SecretContext secretContext) ->
					(secretContext instanceof
						SettingsSecretContext settingsSecretContext) &&
					(settingsSecretContext.getGroupLocalService() ==
						groupLocalService) &&
					Objects.equals(settingsSecretContext.getKey(), key) &&
					(settingsSecretContext.getSettingsLocator() ==
						settingsLocator)),
			Mockito.eq(value)
		);
	}

	private static final String _PEM =
		"-----BEGIN RSA PRIVATE KEY-----\nAAAABBBBCCCC\nDDDDEEEEFFFF" +
			"\n-----END RSA PRIVATE KEY-----";

}