/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.audit.router.internal.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.test.util.ConfigurationTemporarySwapper;
import com.liferay.portal.kernel.audit.AuditException;
import com.liferay.portal.kernel.audit.AuditMessage;
import com.liferay.portal.kernel.audit.AuditRouter;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.CompanyConstants;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Organization;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.UserGroup;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.service.UserGroupRoleLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.test.AssertUtils;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.FeatureFlagTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.OrganizationTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserGroupTestUtil;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.security.audit.AuditMessageProcessor;
import com.liferay.portal.security.audit.configuration.AuditConfiguration;
import com.liferay.portal.security.audit.constants.AuditEventConstants;
import com.liferay.portal.security.audit.context.AuditContext;
import com.liferay.portal.security.audit.context.AuditDeliveryPath;
import com.liferay.portal.security.audit.context.AuditFieldDataType;
import com.liferay.portal.security.audit.event.generators.constants.EventTypes;
import com.liferay.portal.security.audit.router.internal.context.test.TestAuditContext;
import com.liferay.portal.test.rule.FeatureFlag;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceRegistration;

/**
 * @author Christian Moura
 */
@RunWith(Arquillian.class)
public class DefaultAuditRouterTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		Bundle bundle = FrameworkUtil.getBundle(getClass());

		BundleContext bundleContext = bundle.getBundleContext();

		_auditContextServiceRegistration = bundleContext.registerService(
			AuditContext.class,
			new TestAuditContext(
				HashMapBuilder.put(
					"array", AuditFieldDataType.ARRAY
				).put(
					"boolean", AuditFieldDataType.BOOLEAN
				).put(
					"number", AuditFieldDataType.NUMBER
				).put(
					"object", AuditFieldDataType.OBJECT
				).put(
					"string", AuditFieldDataType.STRING
				).build(),
				Collections.singleton(AuditDeliveryPath.DATABASE), 730, 30,
				RandomTestUtil.randomString(), Collections.emptySet(),
				Collections.emptySet()),
			HashMapDictionaryBuilder.<String, Object>put(
				"audit.context.name", "AI_HUB"
			).build());
		_auditMessageProcessorServiceRegistration =
			bundleContext.registerService(
				AuditMessageProcessor.class, _auditMessages::add,
				HashMapDictionaryBuilder.<String, Object>put(
					"eventTypes", "*"
				).build());
	}

	@After
	public void tearDown() throws Exception {
		_auditContextServiceRegistration.unregister();
		_auditMessageProcessorServiceRegistration.unregister();
	}

	@FeatureFlag("LPD-96921")
	@Test
	public void testRoute() throws Exception {
		_testRoute(
			User.class.getName(), "AI_HUB", "ADD", "AI_HUB", "ai_hub.user.add",
			"user");
		_testRoute(
			User.class.getName(), null, "LOGIN",
			AuditEventConstants.CONTEXT_NAME_INSTANCE, "instance.user.login",
			"user");
		_testRoute(
			User.class.getName(), null, StringPool.BLANK,
			AuditEventConstants.CONTEXT_NAME_INSTANCE, "instance.user.unknown",
			"user");
		_testRoute(
			null, null, "ADD", AuditEventConstants.CONTEXT_NAME_INSTANCE,
			"instance.unknown.add", "unknown");

		AuditMessage auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, "ASSIGN",
			RandomTestUtil.randomLong());

		auditMessage.setResourceType("organization");

		_auditRouter.route(auditMessage);

		Assert.assertEquals(
			"instance.organization.assign", auditMessage.getResourceAction());
		Assert.assertEquals("organization", auditMessage.getResourceType());

		auditMessage = _getAuditMessage(
			User.class.getName(), "AI_HUB", RandomTestUtil.randomString(),
			RandomTestUtil.randomLong());

		auditMessage.setAction("submit");

		_auditRouter.route(auditMessage);

		Assert.assertEquals(
			"ai_hub.user.submit", auditMessage.getResourceAction());
		Assert.assertEquals("user", auditMessage.getResourceType());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), "AI_HUB",
			RandomTestUtil.randomString(), RandomTestUtil.randomLong());

		auditMessage.setAction("submit");
		auditMessage.setResourceType("prompt");

		_auditRouter.route(auditMessage);

		Assert.assertEquals(
			"ai_hub.prompt.submit", auditMessage.getResourceAction());
		Assert.assertEquals("prompt", auditMessage.getResourceType());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), "AI_HUB",
			RandomTestUtil.randomString(), RandomTestUtil.randomLong());

		auditMessage.setResourceAction("ai_hub.prompt.submit");

		_auditRouter.route(auditMessage);

		Assert.assertEquals(
			"ai_hub.prompt.submit", auditMessage.getResourceAction());
		Assert.assertNull(auditMessage.getResourceType());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), "AI_HUB",
			RandomTestUtil.randomString(), RandomTestUtil.randomLong());

		String resourceType = RandomTestUtil.randomString();

		auditMessage.setResourceAction("ai_hub.prompt.submit");
		auditMessage.setResourceType(resourceType);

		_auditRouter.route(auditMessage);

		Assert.assertEquals(
			"ai_hub.prompt.submit", auditMessage.getResourceAction());
		Assert.assertEquals(resourceType, auditMessage.getResourceType());

		_regularRole = RoleTestUtil.addRole(RoleConstants.TYPE_REGULAR);
		_userGroup = UserGroupTestUtil.addUserGroup();

		_roleLocalService.addGroupRole(
			_userGroup.getGroupId(), _regularRole.getRoleId());

		_group = GroupTestUtil.addGroup();
		_siteRole = RoleTestUtil.addRole(RoleConstants.TYPE_SITE);
		_user = UserTestUtil.addUser();

		_userGroupRoleLocalService.addUserGroupRoles(
			_user.getUserId(), _group.getGroupId(),
			new long[] {_siteRole.getRoleId()});

		_organization = OrganizationTestUtil.addOrganization();
		_organizationRole = RoleTestUtil.addRole(
			RoleConstants.TYPE_ORGANIZATION);

		_userGroupRoleLocalService.addUserGroupRoles(
			_user.getUserId(), _organization.getGroupId(),
			new long[] {_organizationRole.getRoleId()});

		_userLocalService.addRoleUser(
			_regularRole.getRoleId(), _user.getUserId());
		_userLocalService.addUserGroupUser(
			_userGroup.getUserGroupId(), _user.getUserId());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, RandomTestUtil.randomString(),
			_user.getUserId());

		_auditRouter.route(auditMessage);

		List<String> roleNames = JSONUtil.toStringList(
			JSONFactoryUtil.createJSONArray(auditMessage.getRoles()));

		Assert.assertEquals(
			new ArrayList<>(new TreeSet<>(roleNames)), roleNames);
		Assert.assertTrue(roleNames.contains(_organizationRole.getName()));
		Assert.assertTrue(roleNames.contains(_regularRole.getName()));
		Assert.assertTrue(roleNames.contains(_siteRole.getName()));

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, RandomTestUtil.randomString(),
			_user.getUserId());

		String roles = RandomTestUtil.randomString();

		auditMessage.setRoles(roles);

		_auditRouter.route(auditMessage);

		Assert.assertEquals(roles, auditMessage.getRoles());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, RandomTestUtil.randomString(),
			_userLocalService.getGuestUserId(TestPropsValues.getCompanyId()));

		_auditRouter.route(auditMessage);

		roleNames = JSONUtil.toStringList(
			JSONFactoryUtil.createJSONArray(auditMessage.getRoles()));

		Assert.assertTrue(roleNames.contains(RoleConstants.GUEST));

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, RandomTestUtil.randomString(),
			0);

		_auditRouter.route(auditMessage);

		Assert.assertNull(auditMessage.getRoles());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, RandomTestUtil.randomString(),
			RandomTestUtil.randomLong());

		_auditRouter.route(auditMessage);

		Assert.assertNull(auditMessage.getRoles());

		auditMessage = new AuditMessage(
			CompanyConstants.SYSTEM, _user.getUserId(),
			RandomTestUtil.randomString(), RandomTestUtil.randomString());

		auditMessage.setAction(RandomTestUtil.randomString());
		auditMessage.setResourceAction(RandomTestUtil.randomString());
		auditMessage.setResourceType(RandomTestUtil.randomString());
		auditMessage.setRoles(RandomTestUtil.randomString());

		_auditRouter.route(auditMessage);

		Assert.assertTrue(_auditMessages.contains(auditMessage));
		Assert.assertNull(auditMessage.getAction());
		Assert.assertNull(auditMessage.getResourceAction());
		Assert.assertNull(auditMessage.getResourceType());
		Assert.assertNull(auditMessage.getRoles());

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), "AI_HUB",
			RandomTestUtil.randomString(), RandomTestUtil.randomLong());

		auditMessage.setAdditionalInfo(
			JSONUtil.put(
				"array", JSONUtil.putAll(RandomTestUtil.randomString())
			).put(
				"boolean", RandomTestUtil.randomBoolean()
			).put(
				"number", RandomTestUtil.randomInt()
			).put(
				"object", JSONUtil.put("userId", RandomTestUtil.randomLong())
			).put(
				"string", RandomTestUtil.randomString()
			).put(
				RandomTestUtil.randomString(), RandomTestUtil.randomLong()
			));

		_auditRouter.route(auditMessage);

		Assert.assertTrue(_auditMessages.contains(auditMessage));

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), "AI_HUB",
			RandomTestUtil.randomString(), RandomTestUtil.randomLong());

		auditMessage.setAdditionalInfo(
			JSONFactoryUtil.createJSONObject("{\"number\": null}"));

		_auditRouter.route(auditMessage);

		Assert.assertTrue(_auditMessages.contains(auditMessage));

		auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), null, RandomTestUtil.randomString(),
			RandomTestUtil.randomLong());

		auditMessage.setAdditionalInfo(
			JSONUtil.put("userId", RandomTestUtil.randomLong()));

		_auditRouter.route(auditMessage);

		Assert.assertTrue(_auditMessages.contains(auditMessage));

		String contextName = StringUtil.toUpperCase(
			RandomTestUtil.randomString());
		String resourceAction = RandomTestUtil.randomString();

		_testRouteWithInvalidAuditMessage(
			JSONUtil.put("array", RandomTestUtil.randomString()), "AI_HUB",
			"Additional info field array is not of type ARRAY", null);
		_testRouteWithInvalidAuditMessage(
			JSONUtil.put("boolean", RandomTestUtil.randomString()), "AI_HUB",
			"Additional info field boolean is not of type BOOLEAN", null);
		_testRouteWithInvalidAuditMessage(
			JSONUtil.put("number", RandomTestUtil.randomString()), "AI_HUB",
			"Additional info field number is not of type NUMBER", null);
		_testRouteWithInvalidAuditMessage(
			JSONUtil.put("object", RandomTestUtil.randomString()), "AI_HUB",
			"Additional info field object is not of type OBJECT", null);
		_testRouteWithInvalidAuditMessage(
			JSONUtil.put("string", RandomTestUtil.randomInt()), "AI_HUB",
			"Additional info field string is not of type STRING", null);
		_testRouteWithInvalidAuditMessage(
			JSONUtil.put("timestamp", RandomTestUtil.randomString()), "AI_HUB",
			"Additional info field timestamp is a baseline field", null);
		_testRouteWithInvalidAuditMessage(
			null, "AI_HUB",
			"Resource action instance.user.add does not belong to audit " +
				"context AI_HUB",
			"instance.user.add");
		_testRouteWithInvalidAuditMessage(
			null, contextName,
			"Audit context " + contextName + " is not registered", null);
		_testRouteWithInvalidAuditMessage(
			null, null,
			"Resource action ai_hub.prompt.submit does not belong to audit " +
				"context INSTANCE",
			"ai_hub.prompt.submit");
		_testRouteWithInvalidAuditMessage(
			null, null,
			StringBundler.concat(
				"Resource action ", resourceAction, " does not match format ",
				"\"<contextName>.<resourceType>.<action>\""),
			resourceAction);

		_testRouteWhenAuditIsDisabled();
		_testRouteWhenFeatureFlagIsDisabled();
	}

	private AuditMessage _getAuditMessage(
			String className, String contextName, String eventType, long userId)
		throws Exception {

		return new AuditMessage(
			RandomTestUtil.randomLong(), TestPropsValues.getCompanyId(), userId,
			RandomTestUtil.randomString(), null, RandomTestUtil.randomLong(),
			null, className, RandomTestUtil.randomString(), contextName,
			eventType, null);
	}

	private void _testRoute(
			String className, String contextName, String eventType,
			String expectedContextName, String expectedResourceAction,
			String expectedResourceType)
		throws Exception {

		AuditMessage auditMessage = _getAuditMessage(
			className, contextName, eventType, RandomTestUtil.randomLong());

		_auditRouter.route(auditMessage);

		Assert.assertTrue(_auditMessages.contains(auditMessage));
		Assert.assertEquals(expectedContextName, auditMessage.getContextName());
		Assert.assertEquals(
			expectedResourceAction, auditMessage.getResourceAction());
		Assert.assertEquals(
			expectedResourceType, auditMessage.getResourceType());
	}

	private void _testRouteWhenAuditIsDisabled() throws Exception {
		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				new ConfigurationTemporarySwapper(
					AuditConfiguration.class.getName(),
					HashMapDictionaryBuilder.<String, Object>put(
						"enabled", false
					).build())) {

			AuditMessage auditMessage = _getAuditMessage(
				RandomTestUtil.randomString(), null, EventTypes.ADD,
				RandomTestUtil.randomLong());

			_auditRouter.route(auditMessage);

			Assert.assertFalse(_auditMessages.contains(auditMessage));

			auditMessage = _getAuditMessage(
				RandomTestUtil.randomString(), null,
				EventTypes.AUDIT_CONFIG_CHANGE, RandomTestUtil.randomLong());

			_auditRouter.route(auditMessage);

			Assert.assertTrue(_auditMessages.contains(auditMessage));
		}
	}

	private void _testRouteWhenFeatureFlagIsDisabled() throws Exception {
		try (SafeCloseable safeCloseable =
				FeatureFlagTestUtil.setFeatureFlagsWithSafeCloseable(
					false, "LPD-96921")) {

			AuditMessage auditMessage = _getAuditMessage(
				RandomTestUtil.randomString(), null,
				RandomTestUtil.randomString(), _user.getUserId());

			auditMessage.setAction(RandomTestUtil.randomString());
			auditMessage.setResourceAction(RandomTestUtil.randomString());
			auditMessage.setResourceType(RandomTestUtil.randomString());
			auditMessage.setRoles(RandomTestUtil.randomString());

			_auditRouter.route(auditMessage);

			Assert.assertTrue(_auditMessages.contains(auditMessage));
			Assert.assertNull(auditMessage.getAction());
			Assert.assertEquals(
				AuditEventConstants.CONTEXT_NAME_INSTANCE,
				auditMessage.getContextName());
			Assert.assertNull(auditMessage.getResourceAction());
			Assert.assertNull(auditMessage.getResourceType());
			Assert.assertNull(auditMessage.getRoles());

			String contextName = StringUtil.toUpperCase(
				RandomTestUtil.randomString());

			auditMessage = _getAuditMessage(
				RandomTestUtil.randomString(), contextName,
				RandomTestUtil.randomString(), _user.getUserId());

			_auditRouter.route(auditMessage);

			Assert.assertTrue(_auditMessages.contains(auditMessage));
			Assert.assertEquals(contextName, auditMessage.getContextName());

			auditMessage = _getAuditMessage(
				RandomTestUtil.randomString(), "AI_HUB",
				RandomTestUtil.randomString(), _user.getUserId());

			auditMessage.setAdditionalInfo(
				JSONUtil.put(
					"number", RandomTestUtil.randomString()
				).put(
					"userId", RandomTestUtil.randomLong()
				));

			_auditRouter.route(auditMessage);

			Assert.assertTrue(_auditMessages.contains(auditMessage));
		}
	}

	private void _testRouteWithInvalidAuditMessage(
			JSONObject additionalInfoJSONObject, String contextName,
			String expectedMessage, String resourceAction)
		throws Exception {

		AuditMessage auditMessage = _getAuditMessage(
			RandomTestUtil.randomString(), contextName,
			RandomTestUtil.randomString(), RandomTestUtil.randomLong());

		auditMessage.setAdditionalInfo(additionalInfoJSONObject);
		auditMessage.setResourceAction(resourceAction);

		AssertUtils.assertFailure(
			AuditException.class, expectedMessage,
			() -> _auditRouter.route(auditMessage));

		Assert.assertFalse(_auditMessages.contains(auditMessage));
	}

	private ServiceRegistration<AuditContext> _auditContextServiceRegistration;
	private ServiceRegistration<AuditMessageProcessor>
		_auditMessageProcessorServiceRegistration;
	private final List<AuditMessage> _auditMessages = new ArrayList<>();

	@Inject
	private AuditRouter _auditRouter;

	@DeleteAfterTestRun
	private Group _group;

	@DeleteAfterTestRun
	private Organization _organization;

	@DeleteAfterTestRun
	private Role _organizationRole;

	@DeleteAfterTestRun
	private Role _regularRole;

	@Inject
	private RoleLocalService _roleLocalService;

	@DeleteAfterTestRun
	private Role _siteRole;

	@DeleteAfterTestRun
	private User _user;

	@DeleteAfterTestRun
	private UserGroup _userGroup;

	@Inject
	private UserGroupRoleLocalService _userGroupRoleLocalService;

	@Inject
	private UserLocalService _userLocalService;

}