/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.oauth2.provider.internal.util;

import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

/**
 * @author Christopher Kian
 */
public class OAuth2ClientSecretHashUtilTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testHash() {
		String clientSecret = RandomTestUtil.randomString();

		String hash = OAuth2ClientSecretHashUtil.hash(clientSecret);

		Assert.assertTrue(OAuth2ClientSecretHashUtil.isHash(hash));
		Assert.assertTrue(hash.length() <= 75);
		Assert.assertFalse(hash.contains(clientSecret));
		Assert.assertNotEquals(
			hash, OAuth2ClientSecretHashUtil.hash(clientSecret));
	}

	@Test
	public void testIsHash() {
		Assert.assertFalse(OAuth2ClientSecretHashUtil.isHash(null));
		Assert.assertFalse(
			OAuth2ClientSecretHashUtil.isHash(RandomTestUtil.randomString()));
	}

	@Test
	public void testIsVerified() {
		String clientSecret = RandomTestUtil.randomString();

		String hash = OAuth2ClientSecretHashUtil.hash(clientSecret);

		Assert.assertTrue(
			OAuth2ClientSecretHashUtil.isVerified(clientSecret, hash));
		Assert.assertFalse(OAuth2ClientSecretHashUtil.isVerified(null, hash));
		Assert.assertFalse(
			OAuth2ClientSecretHashUtil.isVerified(
				RandomTestUtil.randomString(), hash));

		Assert.assertFalse(
			OAuth2ClientSecretHashUtil.isVerified(clientSecret, clientSecret));
		Assert.assertFalse(
			OAuth2ClientSecretHashUtil.isVerified(
				clientSecret, "{PBKDF2}AAAA"));
	}

}