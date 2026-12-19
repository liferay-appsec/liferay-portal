/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.login.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.login.web.constants.LoginPortletKeys;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.configuration.test.util.ConfigurationTemporarySwapper;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.PortletConfigFactoryUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.service.PortletLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.servlet.PortletServlet;
import com.liferay.portal.kernel.test.context.ContextUserReplace;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.PrefsPropsTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.Constants;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.HttpComponentsUtil;
import com.liferay.portal.kernel.util.JavaConstants;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.URLCodec;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Álvaro Saugar
 */
@RunWith(Arquillian.class)
public class CreateAccountMVCActionCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testProcessAction() throws Exception {
		try (ConfigurationTemporarySwapper configurationTemporarySwapper =
				new ConfigurationTemporarySwapper(
					"com.liferay.captcha.configuration.CaptchaConfiguration",
					HashMapDictionaryBuilder.<String, Object>put(
						"createAccountCaptchaEnabled", false
					).build());
			SafeCloseable safeCloseable =
				PrefsPropsTestUtil.swapWithSafeCloseable(
					TestPropsValues.getCompanyId(),
					PropsKeys.COMPANY_SECURITY_STRANGERS,
					Boolean.TRUE.toString())) {

			_user1 = UserTestUtil.addUser();

			_assertRedirectLocation(_user1.getEmailAddress());

			String emailAddress =
				StringUtil.toLowerCase(RandomTestUtil.randomString()) +
					"@liferay.com";

			_assertRedirectLocation(emailAddress);

			_user2 = _userLocalService.getUserByEmailAddress(
				TestPropsValues.getCompanyId(), emailAddress);
		}
	}

	private void _assertRedirectLocation(String emailAddress) throws Exception {
		String redirectLocation = _processAction(emailAddress);

		Assert.assertEquals(
			emailAddress, _getParameter(redirectLocation, "login"));
		Assert.assertEquals(
			"/login/login",
			_getParameter(redirectLocation, "mvcRenderCommandName"));
		Assert.assertEquals(
			"/web/guest", _getParameter(redirectLocation, "redirect"));
	}

	private MockLiferayPortletActionRequest _getMockLiferayPortletActionRequest(
			String emailAddress, User guestUser, String redirect)
		throws Exception {

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest();

		mockLiferayPortletActionRequest.addParameter("birthdayDay", "1");
		mockLiferayPortletActionRequest.addParameter("birthdayMonth", "0");
		mockLiferayPortletActionRequest.addParameter("birthdayYear", "1970");
		mockLiferayPortletActionRequest.addParameter(
			Constants.CMD, Constants.ADD);
		mockLiferayPortletActionRequest.addParameter(
			"emailAddress", emailAddress);
		mockLiferayPortletActionRequest.addParameter(
			"firstName", RandomTestUtil.randomString());
		mockLiferayPortletActionRequest.addParameter(
			"lastName", RandomTestUtil.randomString());
		mockLiferayPortletActionRequest.addParameter("password1", "test");
		mockLiferayPortletActionRequest.addParameter("password2", "test");
		mockLiferayPortletActionRequest.addParameter("redirect", redirect);
		mockLiferayPortletActionRequest.addParameter(
			"screenName", RandomTestUtil.randomString());
		mockLiferayPortletActionRequest.setAttribute(
			JavaConstants.JAKARTA_PORTLET_CONFIG,
			PortletConfigFactoryUtil.create(
				_portletLocalService.getPortletById(LoginPortletKeys.LOGIN),
				null));
		mockLiferayPortletActionRequest.setAttribute(
			PortletServlet.PORTLET_SERVLET_REQUEST,
			mockLiferayPortletActionRequest.getHttpServletRequest());
		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.THEME_DISPLAY, _getThemeDisplay(guestUser));

		return mockLiferayPortletActionRequest;
	}

	private String _getParameter(String url, String name) {
		return URLCodec.decodeURL(
			HttpComponentsUtil.getParameter(
				url, _portal.getPortletNamespace(LoginPortletKeys.LOGIN) + name,
				false));
	}

	private ThemeDisplay _getThemeDisplay(User guestUser) throws Exception {
		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(
			_companyLocalService.getCompany(TestPropsValues.getCompanyId()));

		Layout layout = _layoutLocalService.getLayout(
			TestPropsValues.getPlid());

		themeDisplay.setLayoutSet(layout.getLayoutSet());
		themeDisplay.setSiteGroupId(layout.getGroupId());

		themeDisplay.setUser(guestUser);

		return themeDisplay;
	}

	private String _processAction(String emailAddress) throws Exception {
		TestMockLiferayPortletActionResponse
			testMockLiferayPortletActionResponse =
				new TestMockLiferayPortletActionResponse();

		User guestUser = _userLocalService.getGuestUser(
			TestPropsValues.getCompanyId());

		try (ContextUserReplace contextUserReplace = new ContextUserReplace(
				guestUser)) {

			_mvcActionCommand.processAction(
				_getMockLiferayPortletActionRequest(
					emailAddress, guestUser, "/web/guest"),
				testMockLiferayPortletActionResponse);
		}

		return testMockLiferayPortletActionResponse.getRedirectLocation();
	}

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private LayoutLocalService _layoutLocalService;

	@Inject(
		filter = "mvc.command.name=/login/create_account",
		type = MVCActionCommand.class
	)
	private MVCActionCommand _mvcActionCommand;

	@Inject
	private Portal _portal;

	@Inject
	private PortletLocalService _portletLocalService;

	@DeleteAfterTestRun
	private User _user1;

	@DeleteAfterTestRun
	private User _user2;

	@Inject
	private UserLocalService _userLocalService;

	private class TestMockLiferayPortletActionResponse
		extends MockLiferayPortletActionResponse {

		public String getRedirectLocation() {
			return _redirectLocation;
		}

		@Override
		public void sendRedirect(String location) {
			_redirectLocation = location;
		}

		private String _redirectLocation;

	}

}