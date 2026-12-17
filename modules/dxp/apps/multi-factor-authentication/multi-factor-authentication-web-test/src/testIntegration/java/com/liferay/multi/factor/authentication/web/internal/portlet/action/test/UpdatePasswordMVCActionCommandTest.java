/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.multi.factor.authentication.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.portal.configuration.test.util.CompanyConfigurationTemporarySwapper;
import com.liferay.portal.kernel.cookies.constants.CookiesConstants;
import com.liferay.portal.kernel.model.Ticket;
import com.liferay.portal.kernel.model.TicketConstants;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.security.auth.AuthTokenUtil;
import com.liferay.portal.kernel.security.pwd.PasswordEncryptorUtil;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.ServiceContextThreadLocal;
import com.liferay.portal.kernel.service.TicketLocalService;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.Constants;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.HttpComponentsUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.util.Date;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;

/**
 * @author Jorge García Jiménez
 */
@RunWith(Arquillian.class)
public class UpdatePasswordMVCActionCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testProcessAction() throws Exception {
		ServiceContextThreadLocal.pushServiceContext(
			ServiceContextTestUtil.getServiceContext());

		try {
			_testProcessAction();
			_testProcessActionWithMFARedirectingToSignIn();
		}
		finally {
			ServiceContextThreadLocal.popServiceContext();
		}
	}

	private MockLiferayPortletActionRequest _getMockLiferayPortletActionRequest(
			User user)
		throws Exception {

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		mockHttpServletRequest.addParameter(Constants.CMD, Constants.UPDATE);

		String password = RandomTestUtil.randomString();

		mockHttpServletRequest.addParameter("password1", password);
		mockHttpServletRequest.addParameter("password2", password);

		mockHttpServletRequest.addParameter(
			"p_auth", AuthTokenUtil.getToken(mockHttpServletRequest));
		mockHttpServletRequest.setAttribute(
			WebKeys.COMPANY_ID, user.getCompanyId());

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setPathMain(RandomTestUtil.randomString());
		themeDisplay.setURLSignIn(RandomTestUtil.randomString());

		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		mockHttpServletRequest.setCookies(
			new Cookie(CookiesConstants.NAME_COOKIE_SUPPORT, "true"));

		Ticket ticket = _ticketLocalService.addDistinctTicket(
			user.getCompanyId(), User.class.getName(), user.getUserId(),
			TicketConstants.TYPE_PASSWORD, null,
			new Date(System.currentTimeMillis() + Time.HOUR),
			new ServiceContext());

		mockHttpServletRequest.addParameter(
			"ticketId", String.valueOf(ticket.getTicketId()));
		mockHttpServletRequest.addParameter("ticketKey", ticket.getKey());

		ticket.setKey(PasswordEncryptorUtil.encrypt(ticket.getKey()));

		_ticketLocalService.updateTicket(ticket);

		return new MockLiferayPortletActionRequest(mockHttpServletRequest);
	}

	private void _testProcessAction() throws Exception {
		User user = UserTestUtil.addUser();

		CustomMockLiferayPortletActionResponse
			customMockLiferayPortletActionResponse =
				new CustomMockLiferayPortletActionResponse();

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			_getMockLiferayPortletActionRequest(user);

		_mvcActionCommand.processAction(
			mockLiferayPortletActionRequest,
			customMockLiferayPortletActionResponse);

		HttpServletRequest httpServletRequest =
			mockLiferayPortletActionRequest.getHttpServletRequest();

		HttpSession httpSession = httpServletRequest.getSession();

		Assert.assertEquals(
			String.valueOf(user.getUserId()),
			httpSession.getAttribute("j_remoteuser"));

		ThemeDisplay themeDisplay =
			(ThemeDisplay)mockLiferayPortletActionRequest.getAttribute(
				WebKeys.THEME_DISPLAY);

		Assert.assertEquals(
			themeDisplay.getPathMain(),
			customMockLiferayPortletActionResponse.getRedirectLocation());
	}

	private void _testProcessActionWithMFARedirectingToSignIn()
		throws Exception {

		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					new CompanyConfigurationTemporarySwapper(
						TestPropsValues.getCompanyId(),
						"com.liferay.multi.factor.authentication.web." +
							"internal.company.configuration." +
								"MFACompanyConfiguration",
						HashMapDictionaryBuilder.<String, Object>put(
							"enabled", true
						).build())) {

			User user = UserTestUtil.addUser();

			CustomMockLiferayPortletActionResponse
				customMockLiferayPortletActionResponse =
					new CustomMockLiferayPortletActionResponse();

			MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
				_getMockLiferayPortletActionRequest(user);

			_mvcActionCommand.processAction(
				mockLiferayPortletActionRequest,
				customMockLiferayPortletActionResponse);

			HttpServletRequest httpServletRequest =
				mockLiferayPortletActionRequest.getHttpServletRequest();

			HttpSession httpSession = httpServletRequest.getSession();

			Assert.assertNull(httpSession.getAttribute("j_remoteuser"));

			ThemeDisplay themeDisplay =
				(ThemeDisplay)mockLiferayPortletActionRequest.getAttribute(
					WebKeys.THEME_DISPLAY);

			Assert.assertEquals(
				HttpComponentsUtil.addParameter(
					themeDisplay.getURLSignIn(), "redirect",
					themeDisplay.getPathMain()),
				customMockLiferayPortletActionResponse.getRedirectLocation());
		}
	}

	@Inject(filter = "mvc.command.name=/login/update_password")
	private MVCActionCommand _mvcActionCommand;

	@Inject
	private TicketLocalService _ticketLocalService;

	private class CustomMockLiferayPortletActionResponse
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