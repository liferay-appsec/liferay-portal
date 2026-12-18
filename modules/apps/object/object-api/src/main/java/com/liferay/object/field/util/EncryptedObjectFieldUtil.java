/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.field.util;

import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.encryptor.Encryptor;
import com.liferay.portal.kernel.encryptor.EncryptorException;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Base64;
import com.liferay.portal.kernel.util.PropsValues;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.StandardCharsets;

import java.security.Key;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * @author Manuele Castro
 */
public class EncryptedObjectFieldUtil {

	public static String decrypt(String encryptedString, Encryptor encryptor)
		throws EncryptorException {

		Key key = _getKey();
		Key legacyKey = _getLegacyKey();

		if ((legacyKey == null) || !_isAESKey(key) ||
			(_isMarked(encryptedString) && !_isAESKey(legacyKey))) {

			return _decrypt(encryptedString, encryptor, key);
		}

		try {
			return _decrypt(encryptedString, encryptor, key);
		}
		catch (EncryptorException encryptorException) {
			if (_log.isDebugEnabled()) {
				_log.debug(encryptorException);
			}

			return _decryptLegacy(encryptedString, encryptor, legacyKey);
		}
	}

	public static String encrypt(Encryptor encryptor, String plaintext)
		throws EncryptorException {

		Key key = _getKey();

		if (!_isAESKey(key)) {
			return encryptor.encrypt(key, plaintext);
		}

		return StringBundler.concat(
			_MARKER_PREFIX, encryptor.encryptAuthenticated(key, plaintext),
			StringPool.CLOSE_CURLY_BRACE);
	}

	private static String _decrypt(
			String encryptedString, Encryptor encryptor, Key key)
		throws EncryptorException {

		if (!_isAESKey(key)) {
			return encryptor.decrypt(key, _getCiphertext(encryptedString));
		}

		if (_isMarked(encryptedString)) {
			return encryptor.decryptAuthenticated(
				key, _getCiphertext(encryptedString));
		}

		try {
			return encryptor.decryptAuthenticated(key, encryptedString);
		}
		catch (EncryptorException encryptorException) {
			if (_log.isDebugEnabled()) {
				_log.debug(encryptorException);
			}

			return _decryptECB(key, encryptedString);
		}
	}

	private static String _decryptECB(Key key, String encryptedString)
		throws EncryptorException {

		try {
			Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");

			cipher.init(Cipher.DECRYPT_MODE, key);

			return _toString(cipher.doFinal(Base64.decode(encryptedString)));
		}
		catch (Exception exception) {
			throw new EncryptorException(exception);
		}
	}

	private static String _decryptLegacy(
			String encryptedString, Encryptor encryptor, Key legacyKey)
		throws EncryptorException {

		if (_isAESKey(legacyKey)) {
			return _decrypt(encryptedString, encryptor, legacyKey);
		}

		try {
			return _toString(
				encryptor.decryptUnencodedAsBytes(
					legacyKey, Base64.decode(encryptedString)));
		}
		catch (Exception exception) {
			throw new EncryptorException(exception);
		}
	}

	private static String _getCiphertext(String encryptedString) {
		if (!_isMarked(encryptedString)) {
			return encryptedString;
		}

		return encryptedString.substring(
			_MARKER_PREFIX.length(),
			encryptedString.length() - StringPool.CLOSE_CURLY_BRACE.length());
	}

	private static Key _getKey() {
		return new SecretKeySpec(
			Base64.decode(PropsValues.OBJECT_ENCRYPTION_KEY),
			PropsValues.OBJECT_ENCRYPTION_ALGORITHM);
	}

	private static Key _getLegacyKey() {
		if (Validator.isNull(PropsValues.OBJECT_ENCRYPTION_KEY_LEGACY)) {
			return null;
		}

		String algorithm = PropsValues.OBJECT_ENCRYPTION_ALGORITHM_LEGACY;

		if (Validator.isNull(algorithm)) {
			algorithm = PropsValues.OBJECT_ENCRYPTION_ALGORITHM;
		}

		return new SecretKeySpec(
			Base64.decode(PropsValues.OBJECT_ENCRYPTION_KEY_LEGACY), algorithm);
	}

	private static boolean _isAESKey(Key key) {
		return StringUtil.equalsIgnoreCase(key.getAlgorithm(), "AES");
	}

	private static boolean _isMarked(String encryptedString) {
		if (encryptedString.startsWith(_MARKER_PREFIX) &&
			encryptedString.endsWith(StringPool.CLOSE_CURLY_BRACE)) {

			return true;
		}

		return false;
	}

	private static String _toString(byte[] bytes)
		throws CharacterCodingException {

		CharsetDecoder charsetDecoder = StandardCharsets.UTF_8.newDecoder();

		return String.valueOf(charsetDecoder.decode(ByteBuffer.wrap(bytes)));
	}

	private static final String _MARKER_PREFIX = "${aesGcm:v1:";

	private static final Log _log = LogFactoryUtil.getLog(
		EncryptedObjectFieldUtil.class);

}