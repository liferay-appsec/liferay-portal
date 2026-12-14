/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.field.util;

import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.encryptor.Encryptor;
import com.liferay.portal.kernel.encryptor.EncryptorException;
import com.liferay.portal.kernel.test.util.PropsValuesTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.Base64;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.nio.charset.StandardCharsets;

import java.security.Key;

import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Manuele Castro
 */
public class EncryptedObjectFieldUtilTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testDecrypt() throws Exception {
		_testDecrypt();
		_testDecryptWithBlowfishKey();
		_testDecryptWithLegacyAESKey();
		_testDecryptWithLegacyBlowfishKey();
	}

	@Test
	public void testEncrypt() throws Exception {
		String ciphertext = RandomTestUtil.randomString();
		String value = RandomTestUtil.randomString();

		Mockito.doReturn(
			ciphertext
		).when(
			_encryptor
		).encryptAuthenticated(
			_key, value
		);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "AES");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY",
					Base64.encode(_key.getEncoded()))) {

			Assert.assertEquals(
				"${aesGcm:v1:" + ciphertext + StringPool.CLOSE_CURLY_BRACE,
				EncryptedObjectFieldUtil.encrypt(_encryptor, value));
		}

		Key blowfishKey = new SecretKeySpec(new byte[16], "Blowfish");

		Mockito.doReturn(
			ciphertext
		).when(
			_encryptor
		).encrypt(
			blowfishKey, value
		);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "Blowfish");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY",
					Base64.encode(blowfishKey.getEncoded()))) {

			Assert.assertEquals(
				ciphertext,
				EncryptedObjectFieldUtil.encrypt(_encryptor, value));
		}
	}

	private String _encryptECB(Key key, byte[] bytes) throws Exception {
		Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");

		cipher.init(Cipher.ENCRYPT_MODE, key);

		return Base64.encode(cipher.doFinal(bytes));
	}

	private void _testDecrypt() throws Exception {
		Mockito.doThrow(
			new EncryptorException()
		).when(
			_encryptor
		).decryptAuthenticated(
			Mockito.eq(_key), Mockito.anyString()
		);

		String ciphertext = RandomTestUtil.randomString();
		String value = RandomTestUtil.randomString();

		Mockito.doReturn(
			value
		).when(
			_encryptor
		).decryptAuthenticated(
			_key, ciphertext
		);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "AES");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY",
					Base64.encode(_key.getEncoded()))) {

			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					"${aesGcm:v1:" + ciphertext + StringPool.CLOSE_CURLY_BRACE,
					_encryptor));
			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					_encryptECB(_key, value.getBytes(StandardCharsets.UTF_8)),
					_encryptor));
			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(ciphertext, _encryptor));

			Assert.assertThrows(
				EncryptorException.class,
				() -> EncryptedObjectFieldUtil.decrypt(
					"${aesGcm:v1:" + RandomTestUtil.randomString() +
						StringPool.CLOSE_CURLY_BRACE,
					_encryptor));
			Assert.assertThrows(
				EncryptorException.class,
				() -> EncryptedObjectFieldUtil.decrypt(
					RandomTestUtil.randomString(), _encryptor));
			Assert.assertThrows(
				EncryptorException.class,
				() -> EncryptedObjectFieldUtil.decrypt(
					_encryptECB(_key, new byte[] {(byte)0xC3, (byte)0x28}),
					_encryptor));
		}
	}

	private void _testDecryptWithBlowfishKey() throws Exception {
		Key blowfishKey = new SecretKeySpec(new byte[16], "Blowfish");
		String ciphertext = RandomTestUtil.randomString();
		String value = RandomTestUtil.randomString();

		Mockito.doReturn(
			value
		).when(
			_encryptor
		).decrypt(
			blowfishKey, ciphertext
		);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "Blowfish");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY",
					Base64.encode(blowfishKey.getEncoded()))) {

			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					"${aesGcm:v1:" + ciphertext + StringPool.CLOSE_CURLY_BRACE,
					_encryptor));
			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(ciphertext, _encryptor));
		}
	}

	private void _testDecryptWithLegacyAESKey() throws Exception {
		Key legacyKey = new SecretKeySpec(
			Arrays.copyOf(RandomTestUtil.randomBytes(), 16), "AES");

		Mockito.doThrow(
			new EncryptorException()
		).when(
			_encryptor
		).decryptAuthenticated(
			Mockito.any(Key.class), Mockito.anyString()
		);

		String legacyCiphertext = RandomTestUtil.randomString();
		String value = RandomTestUtil.randomString();

		Mockito.doReturn(
			value
		).when(
			_encryptor
		).decryptAuthenticated(
			legacyKey, legacyCiphertext
		);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "AES");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM_LEGACY", StringPool.BLANK);
			SafeCloseable safeCloseable3 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY", Base64.encode(_key.getEncoded()));
			SafeCloseable safeCloseable4 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY_LEGACY",
					Base64.encode(legacyKey.getEncoded()))) {

			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					"${aesGcm:v1:" + legacyCiphertext +
						StringPool.CLOSE_CURLY_BRACE,
					_encryptor));
			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					_encryptECB(_key, value.getBytes(StandardCharsets.UTF_8)),
					_encryptor));
			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					_encryptECB(
						legacyKey, value.getBytes(StandardCharsets.UTF_8)),
					_encryptor));
		}
	}

	private void _testDecryptWithLegacyBlowfishKey() throws Exception {
		Mockito.doThrow(
			new EncryptorException()
		).when(
			_encryptor
		).decryptAuthenticated(
			Mockito.eq(_key), Mockito.anyString()
		);

		String ciphertext = RandomTestUtil.randomString();
		String value = RandomTestUtil.randomString();

		Mockito.doReturn(
			value
		).when(
			_encryptor
		).decryptAuthenticated(
			_key, ciphertext
		);

		Key blowfishKey = new SecretKeySpec(new byte[16], "Blowfish");

		Mockito.doReturn(
			new byte[] {(byte)0xC3, (byte)0x28}
		).when(
			_encryptor
		).decryptUnencodedAsBytes(
			Mockito.eq(blowfishKey), Mockito.any(byte[].class)
		);

		String blowfishCiphertext = Base64.encode(RandomTestUtil.randomBytes());

		Mockito.doReturn(
			value.getBytes(StandardCharsets.UTF_8)
		).when(
			_encryptor
		).decryptUnencodedAsBytes(
			blowfishKey, Base64.decode(blowfishCiphertext)
		);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "AES");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM_LEGACY", "Blowfish");
			SafeCloseable safeCloseable3 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY", Base64.encode(_key.getEncoded()));
			SafeCloseable safeCloseable4 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY_LEGACY",
					Base64.encode(blowfishKey.getEncoded()))) {

			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					blowfishCiphertext, _encryptor));

			Assert.assertThrows(
				EncryptorException.class,
				() -> EncryptedObjectFieldUtil.decrypt(
					"${aesGcm:v1:" + blowfishCiphertext +
						StringPool.CLOSE_CURLY_BRACE,
					_encryptor));
			Assert.assertThrows(
				EncryptorException.class,
				() -> EncryptedObjectFieldUtil.decrypt(
					Base64.encode(RandomTestUtil.randomBytes()), _encryptor));

			String randomString = RandomTestUtil.randomString();

			Mockito.doReturn(
				randomString.getBytes(StandardCharsets.UTF_8)
			).when(
				_encryptor
			).decryptUnencodedAsBytes(
				Mockito.eq(blowfishKey), Mockito.any(byte[].class)
			);

			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(
					_encryptECB(_key, value.getBytes(StandardCharsets.UTF_8)),
					_encryptor));
			Assert.assertEquals(
				value,
				EncryptedObjectFieldUtil.decrypt(ciphertext, _encryptor));
		}
	}

	private final Encryptor _encryptor = Mockito.mock(Encryptor.class);
	private final Key _key = new SecretKeySpec(
		Arrays.copyOf(RandomTestUtil.randomBytes(), 16), "AES");

}