/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.invitation.invite.members.internal.events.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.invitation.invite.members.model.MemberRequest;
import com.liferay.invitation.invite.members.service.MemberRequestLocalService;
import com.liferay.portal.kernel.events.LifecycleAction;
import com.liferay.portal.kernel.events.LifecycleEvent;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.HttpComponentsUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Álvaro Saugar
 */
@RunWith(Arquillian.class)
public class LoginPostActionTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testProcessLifecycleEvent() throws Exception {
		_group = GroupTestUtil.addGroup();

		_user1 = UserTestUtil.addUser();

		MockHttpServletRequest mockHttpServletRequest =
			_getMockHttpServletRequest(_user1);

		String portletId = RandomTestUtil.randomString();

		mockHttpServletRequest.setParameter("p_p_id", portletId);

		MemberRequest memberRequest = _addMemberRequest();

		mockHttpServletRequest.setParameter(
			_portal.getPortletNamespace(portletId) + "key",
			memberRequest.getKey());

		_assertReceiverUserId(memberRequest, mockHttpServletRequest, _user1);

		_user2 = UserTestUtil.addUser();

		mockHttpServletRequest = _getMockHttpServletRequest(_user2);

		memberRequest = _addMemberRequest();

		mockHttpServletRequest.setParameter(
			"redirect",
			HttpComponentsUtil.addParameter(
				HttpComponentsUtil.addParameter(
					"http://localhost/" + RandomTestUtil.randomString(),
					"p_p_id", portletId),
				_portal.getPortletNamespace(portletId) + "key",
				memberRequest.getKey()));

		_assertReceiverUserId(memberRequest, mockHttpServletRequest, _user2);
	}

	private MemberRequest _addMemberRequest() throws Exception {
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(_group.getGroupId());

		serviceContext.setAttribute(
			"createAccountURL",
			"http://localhost/" + RandomTestUtil.randomString());
		serviceContext.setAttribute(
			"loginURL", "http://localhost/" + RandomTestUtil.randomString());
		serviceContext.setAttribute(
			"redirectURL", "http://localhost/" + RandomTestUtil.randomString());

		return _memberRequestLocalService.addMemberRequest(
			TestPropsValues.getUserId(), _group.getGroupId(), 0,
			RandomTestUtil.randomString() + "@liferay.com", 0, 0,
			serviceContext);
	}

	private void _assertReceiverUserId(
			MemberRequest memberRequest,
			MockHttpServletRequest mockHttpServletRequest, User user)
		throws Exception {

		_lifecycleAction.processLifecycleEvent(
			new LifecycleEvent(
				mockHttpServletRequest, new MockHttpServletResponse()));

		memberRequest = _memberRequestLocalService.getMemberRequest(
			memberRequest.getMemberRequestId());

		Assert.assertEquals(
			user.getUserId(), memberRequest.getReceiverUserId());
	}

	private MockHttpServletRequest _getMockHttpServletRequest(User user) {
		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		mockHttpServletRequest.setAttribute(WebKeys.USER, user);

		return mockHttpServletRequest;
	}

	@DeleteAfterTestRun
	private Group _group;

	@Inject(
		filter = "component.name=com.liferay.invitation.invite.members.internal.events.LoginPostAction",
		type = LifecycleAction.class
	)
	private LifecycleAction _lifecycleAction;

	@Inject
	private MemberRequestLocalService _memberRequestLocalService;

	@Inject
	private Portal _portal;

	@DeleteAfterTestRun
	private User _user1;

	@DeleteAfterTestRun
	private User _user2;

}