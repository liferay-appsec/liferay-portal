/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.oauth2.provider.internal.util;

import com.liferay.petra.io.BigEndianCodec;
import com.liferay.portal.kernel.security.SecureRandomUtil;
import com.liferay.portal.kernel.util.Base64;

import java.nio.ByteBuffer;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;

import java.util.Arrays;

import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * @author Christopher Kian
 */
public class OAuth2ClientSecretHashUtil {

	public static String hash(String clientSecret) {
		byte[] saltBytes = new byte[_SALT_BYTES_LENGTH];

		for (int i = 0; i < _SALT_BYTES_LENGTH; i += 8) {
			BigEndianCodec.putLong(saltBytes, i, SecureRandomUtil.nextLong());
		}

		byte[] keyBytes = _deriveKey(clientSecret, saltBytes);

		try {
			ByteBuffer byteBuffer = ByteBuffer.allocate(
				saltBytes.length + keyBytes.length);

			byteBuffer.put(saltBytes);
			byteBuffer.put(keyBytes);

			return _PREFIX + Base64.encode(byteBuffer.array());
		}
		finally {
			Arrays.fill(keyBytes, (byte)0);
		}
	}

	public static boolean isHash(String clientSecret) {
		if ((clientSecret != null) && clientSecret.startsWith(_PREFIX)) {
			return true;
		}

		return false;
	}

	public static boolean isVerified(String clientSecret, String hash) {
		if ((clientSecret == null) || !isHash(hash)) {
			return false;
		}

		byte[] hashBytes = Base64.decode(hash.substring(_PREFIX.length()));

		if ((hashBytes == null) ||
			(hashBytes.length != (_SALT_BYTES_LENGTH + (_KEY_SIZE / 8)))) {

			return false;
		}

		byte[] keyBytes = _deriveKey(
			clientSecret, Arrays.copyOf(hashBytes, _SALT_BYTES_LENGTH));

		try {
			return MessageDigest.isEqual(
				Arrays.copyOfRange(
					hashBytes, _SALT_BYTES_LENGTH, hashBytes.length),
				keyBytes);
		}
		finally {
			Arrays.fill(keyBytes, (byte)0);
		}
	}

	private static byte[] _deriveKey(String clientSecret, byte[] saltBytes) {
		char[] clientSecretChars = clientSecret.toCharArray();

		PBEKeySpec pbeKeySpec = new PBEKeySpec(
			clientSecretChars, saltBytes, 600000, _KEY_SIZE);

		try {
			SecretKeyFactory secretKeyFactory = SecretKeyFactory.getInstance(
				"PBKDF2WithHmacSHA256");

			SecretKey secretKey = secretKeyFactory.generateSecret(pbeKeySpec);

			return secretKey.getEncoded();
		}
		catch (GeneralSecurityException generalSecurityException) {
			throw new IllegalStateException(generalSecurityException);
		}
		finally {
			Arrays.fill(clientSecretChars, '\0');

			pbeKeySpec.clearPassword();
		}
	}

	private static final int _KEY_SIZE = 256;

	private static final String _PREFIX = "{PBKDF2}";

	private static final int _SALT_BYTES_LENGTH = 16;

}