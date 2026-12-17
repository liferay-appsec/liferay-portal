/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.fips.internal.osgi.commands.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.object.constants.ObjectEntryFolderConstants;
import com.liferay.object.field.builder.EncryptedObjectFieldBuilder;
import com.liferay.object.field.util.EncryptedObjectFieldUtil;
import com.liferay.object.field.util.ObjectFieldUtil;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.model.ObjectField;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.object.service.ObjectFieldLocalService;
import com.liferay.object.test.util.EncryptedObjectFieldTestUtil;
import com.liferay.object.test.util.ObjectDefinitionTestUtil;
import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.test.util.ConfigurationTestUtil;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.dao.orm.EntityCacheUtil;
import com.liferay.portal.kernel.encryptor.Encryptor;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.pwd.PasswordEncryptorUtil;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.PropsValuesTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.Base64;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.MapUtil;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.ProxyUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.io.Serializable;

import java.lang.reflect.InvocationTargetException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import java.util.List;
import java.util.Objects;

import javax.crypto.spec.SecretKeySpec;

import org.junit.After;
import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Jorge García Jiménez
 */
@RunWith(Arquillian.class)
public class FIPSOSGiCommandsTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@After
	public void tearDown() throws Exception {
		ConfigurationTestUtil.deleteConfiguration(
			_KEY_MANAGER_CONFIGURATION_PID);
	}

	@Test
	public void testCheck() throws Exception {
		_user = UserTestUtil.addUser();

		try (AutoCloseable autoCloseable =
				ReflectionTestUtil.setFieldValueWithAutoCloseable(
					PasswordEncryptorUtil.class,
					"_PASSWORDS_ENCRYPTION_ALGORITHM", "MD5")) {

			String password = RandomTestUtil.randomString(14);

			_userLocalService.updatePassword(
				_user.getUserId(), password, password, false, true);
		}

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"COMPANY_ENCRYPTION_ALGORITHM", "AES", false);
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"DEFAULT_ADMIN_PASSWORD", RandomTestUtil.randomString(14));
			SafeCloseable safeCloseable3 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"PASSWORDS_DEFAULT_POLICY_MIN_LENGTH", 14);
			SafeCloseable safeCloseable4 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"PASSWORDS_ENCRYPTION_ALGORITHM",
					"PBKDF2WithHmacSHA256/256/1300000", false);
			SafeCloseable safeCloseable5 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"TUNNEL_UTIL_VERIFY_SSL_HOSTNAME", "true", false);
			SafeCloseable safeCloseable6 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"TUNNELING_SERVLET_ENCRYPTION_ALGORITHM", "AES")) {

			String message = _check();

			Assert.assertTrue(
				message,
				message.startsWith(
					"No FIPS boot blockers were found\nThe following stored " +
						"hash formats were found:\n"));
			Assert.assertTrue(message, message.contains("\n\tMD5: "));
			Assert.assertTrue(
				message,
				message.endsWith(
					"The JVM's security providers, SecureRandom provider, " +
						"and TLS and certificate revocation properties are " +
							"checked only when FIPS mode boots"));
		}

		try (SafeCloseable safeCloseable =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"PASSWORDS_DEFAULT_POLICY_MIN_LENGTH", 13)) {

			String message = _check();

			Assert.assertTrue(
				message,
				message.startsWith(
					"The following FIPS boot blockers were found:"));
			Assert.assertFalse(message, message.contains("Key Encryption Key"));
			Assert.assertTrue(
				message,
				message.contains(
					StringBundler.concat(
						"Passwords: FIPS mode requires the property \"",
						PropsKeys.PASSWORDS_DEFAULT_POLICY_MIN_LENGTH,
						"\" to be at least 14")));
			Assert.assertTrue(
				message,
				message.endsWith(
					"The JVM's security providers, SecureRandom provider, " +
						"and TLS and certificate revocation properties are " +
							"checked only when FIPS mode boots"));
		}

		ConfigurationTestUtil.saveConfiguration(
			_KEY_MANAGER_CONFIGURATION_PID,
			HashMapDictionaryBuilder.<String, Object>put(
				"companyKEKIdentifier", RandomTestUtil.randomString()
			).build());

		String message = _check();

		Assert.assertTrue(
			message,
			message.contains(
				StringBundler.concat(
					"Key Encryption Key: Unable to reach the key encryption ",
					"key for company ", TestPropsValues.getCompanyId(), ": ")));
	}

	@Test
	public void testReencryptObjectEntries() throws Exception {
		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "Blowfish");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY",
					EncryptedObjectFieldTestUtil.generateKey("Blowfish"))) {

			Assert.assertEquals(
				StringBundler.concat(
					"Re-encrypting requires the property \"",
					PropsKeys.OBJECT_ENCRYPTION_ALGORITHM, "\" to be AES"),
				_reencryptObjectEntries());
		}

		try (SafeCloseable safeCloseable =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"FIPS_ENABLED", true)) {

			Assert.assertEquals(
				"Re-encrypting is not allowed in FIPS mode",
				_reencryptObjectEntries());
		}

		_objectDefinition = ObjectDefinitionTestUtil.publishObjectDefinition();

		_testReencryptObjectEntriesWithLegacyKey("AES");
		_testReencryptObjectEntriesWithLegacyKey("Blowfish");
	}

	private ObjectField _addEncryptedObjectField() throws Exception {
		return ObjectFieldUtil.addCustomObjectField(
			new EncryptedObjectFieldBuilder(
			).userId(
				TestPropsValues.getUserId()
			).labelMap(
				RandomTestUtil.randomLocaleStringMap()
			).name(
				"encrypted"
			).objectDefinitionId(
				_objectDefinition.getObjectDefinitionId()
			).build());
	}

	private ObjectEntry _addObjectEntry(ObjectField objectField)
		throws Exception {

		return _objectEntryLocalService.addObjectEntry(
			0, TestPropsValues.getUserId(),
			_objectDefinition.getObjectDefinitionId(),
			ObjectEntryFolderConstants.PARENT_OBJECT_ENTRY_FOLDER_ID_DEFAULT,
			null,
			HashMapBuilder.<String, Serializable>put(
				objectField.getName(), RandomTestUtil.randomString()
			).build(),
			ServiceContextTestUtil.getServiceContext());
	}

	private void _assertReencrypted(
			String expectedValue, ObjectEntry objectEntry,
			ObjectField objectField)
		throws Exception {

		String encryptedString = _getEncryptedString(objectEntry, objectField);

		Assert.assertTrue(
			encryptedString,
			encryptedString.startsWith(EncryptedObjectFieldUtil.MARKER_PREFIX));

		Assert.assertEquals(
			expectedValue,
			MapUtil.getString(
				_objectEntryLocalService.getValues(
					objectEntry.getObjectEntryId()),
				objectField.getName()));

		EntityCacheUtil.removeResult(
			objectEntry.getClass(), objectEntry.getPrimaryKeyObj());

		ObjectEntry reencryptedObjectEntry =
			_objectEntryLocalService.getObjectEntry(
				objectEntry.getObjectEntryId());

		Assert.assertEquals(
			objectEntry.getModifiedDate(),
			reencryptedObjectEntry.getModifiedDate());
		Assert.assertEquals(
			objectEntry.getVersion(), reencryptedObjectEntry.getVersion());
	}

	private String _check() {
		return ReflectionTestUtil.invoke(
			_fipsOSGiCommands, "check", new Class<?>[0]);
	}

	private String _getEncryptedString(
			ObjectEntry objectEntry, ObjectField objectField)
		throws Exception {

		try (Connection connection = DataAccess.getConnection();

			PreparedStatement preparedStatement = connection.prepareStatement(
				StringBundler.concat(
					"select ", objectField.getDBColumnName(), " from ",
					objectField.getDBTableName(), " where ",
					_objectDefinition.getPKObjectFieldDBColumnName(),
					" = ?"))) {

			preparedStatement.setLong(1, objectEntry.getObjectEntryId());

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				resultSet.next();

				return resultSet.getString(objectField.getDBColumnName());
			}
		}
	}

	private Encryptor _getEncryptor(
		String encryptedString, UnsafeRunnable<Exception> unsafeRunnable) {

		return (Encryptor)ProxyUtil.newProxyInstance(
			Encryptor.class.getClassLoader(), new Class<?>[] {Encryptor.class},
			(proxy, method, arguments) -> {
				if (Objects.equals(method.getName(), "decryptAuthenticated") &&
					Objects.equals(arguments[1], encryptedString)) {

					unsafeRunnable.run();
				}

				try {
					return method.invoke(_encryptor, arguments);
				}
				catch (InvocationTargetException invocationTargetException) {
					throw invocationTargetException.getCause();
				}
			});
	}

	private String _reencryptObjectEntries() throws Exception {
		return ReflectionTestUtil.invoke(
			_fipsOSGiCommands, "reencryptObjectEntries",
			new Class<?>[] {String[].class},
			new Object[] {
				new String[] {String.valueOf(TestPropsValues.getCompanyId())}
			});
	}

	private void _setEncryptedString(
			String encryptedString, ObjectEntry objectEntry,
			ObjectField objectField)
		throws Exception {

		try (Connection connection = DataAccess.getConnection();

			PreparedStatement preparedStatement = connection.prepareStatement(
				StringBundler.concat(
					"update ", objectField.getDBTableName(), " set ",
					objectField.getDBColumnName(), " = ? where ",
					_objectDefinition.getPKObjectFieldDBColumnName(),
					" = ?"))) {

			preparedStatement.setString(1, encryptedString);
			preparedStatement.setLong(2, objectEntry.getObjectEntryId());

			preparedStatement.executeUpdate();
		}
	}

	private void _testReencryptObjectEntriesWithLegacyKey(
			String legacyAlgorithm)
		throws Exception {

		String key = EncryptedObjectFieldTestUtil.generateKey("AES");
		String legacyKey = EncryptedObjectFieldTestUtil.generateKey(
			legacyAlgorithm);

		try (SafeCloseable safeCloseable1 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ALGORITHM", "AES");
			SafeCloseable safeCloseable2 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_ENABLED", true);
			SafeCloseable safeCloseable3 =
				PropsValuesTestUtil.swapWithSafeCloseable(
					"OBJECT_ENCRYPTION_KEY", key)) {

			ObjectField objectField = _addEncryptedObjectField();

			SecretKeySpec secretKeySpec = new SecretKeySpec(
				Base64.decode(key), "AES");
			String value1 = RandomTestUtil.randomString();
			ObjectEntry objectEntry1 = _addObjectEntry(objectField);

			_setEncryptedString(
				_encryptor.encrypt(secretKeySpec, value1), objectEntry1,
				objectField);

			String value2 = RandomTestUtil.randomString();
			ObjectEntry objectEntry2 = _addObjectEntry(objectField);

			_setEncryptedString(
				_encryptor.encrypt(
					new SecretKeySpec(
						Base64.decode(legacyKey), legacyAlgorithm),
					value2),
				objectEntry2, objectField);

			String encryptedString3 = _encryptor.encrypt(
				secretKeySpec, RandomTestUtil.randomString());
			String value3 = RandomTestUtil.randomString();
			ObjectEntry objectEntry3 = _addObjectEntry(objectField);

			_setEncryptedString(encryptedString3, objectEntry3, objectField);

			String encryptedString4 =
				"${aesGcm:v1:" + RandomTestUtil.randomString() +
					StringPool.CLOSE_CURLY_BRACE;
			ObjectEntry objectEntry4 = _addObjectEntry(objectField);

			_setEncryptedString(encryptedString4, objectEntry4, objectField);

			try (AutoCloseable autoCloseable =
					ReflectionTestUtil.setFieldValueWithAutoCloseable(
						_fipsOSGiCommands, "_encryptor",
						_getEncryptor(
							encryptedString3,
							() -> _setEncryptedString(
								EncryptedObjectFieldUtil.encrypt(
									_encryptor, value3),
								objectEntry3, objectField)));
				LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
					"com.liferay.portal.security.fips.internal.osgi.commands." +
						"FIPSOSGiCommands",
					LoggerTestUtil.WARN);
				SafeCloseable safeCloseable4 =
					PropsValuesTestUtil.swapWithSafeCloseable(
						"OBJECT_ENCRYPTION_ALGORITHM_LEGACY", legacyAlgorithm);
				SafeCloseable safeCloseable5 =
					PropsValuesTestUtil.swapWithSafeCloseable(
						"OBJECT_ENCRYPTION_KEY_LEGACY", legacyKey)) {

				String message = _reencryptObjectEntries();

				Assert.assertTrue(
					message,
					message.contains(
						StringBundler.concat(
							_objectDefinition.getName(), StringPool.PERIOD,
							objectField.getName(), " in company ",
							TestPropsValues.getCompanyId(),
							": 2 re-encrypted, 1 changed during ",
							"re-encryption, 1 cannot be decrypted")));

				List<LogEntry> logEntries = logCapture.getLogEntries();

				LogEntry logEntry = logEntries.get(0);

				Assert.assertEquals(
					StringBundler.concat(
						"Unable to decrypt object field \"",
						objectField.getName(), "\" of object entry ",
						objectEntry4.getObjectEntryId()),
					logEntry.getMessage());

				Assert.assertEquals(
					logEntries.toString(), 1, logEntries.size());

				message = _reencryptObjectEntries();

				Assert.assertTrue(
					message,
					message.contains(
						": 0 re-encrypted, 0 changed during re-encryption, 1 " +
							"cannot be decrypted"));
			}

			try (SafeCloseable safeCloseable4 =
					PropsValuesTestUtil.swapWithSafeCloseable(
						"FIPS_ENABLED", true)) {

				_assertReencrypted(value1, objectEntry1, objectField);
				_assertReencrypted(value2, objectEntry2, objectField);
				_assertReencrypted(value3, objectEntry3, objectField);
			}

			Assert.assertEquals(
				encryptedString4,
				_getEncryptedString(objectEntry4, objectField));

			_objectFieldLocalService.deleteObjectField(objectField);
		}
	}

	private static final String _KEY_MANAGER_CONFIGURATION_PID =
		"com.liferay.portal.security.key.internal.profile.configuration." +
			"KeyManagerConfiguration";

	@Inject
	private Encryptor _encryptor;

	@Inject(
		filter = "component.name=com.liferay.portal.security.fips.internal.osgi.commands.FIPSOSGiCommands",
		type = Inject.NoType.class
	)
	private Object _fipsOSGiCommands;

	@DeleteAfterTestRun
	private ObjectDefinition _objectDefinition;

	@Inject
	private ObjectEntryLocalService _objectEntryLocalService;

	@Inject
	private ObjectFieldLocalService _objectFieldLocalService;

	@DeleteAfterTestRun
	private User _user;

	@Inject
	private UserLocalService _userLocalService;

}