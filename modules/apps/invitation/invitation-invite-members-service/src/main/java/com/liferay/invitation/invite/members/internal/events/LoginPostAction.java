/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.invitation.invite.members.internal.events;

import com.liferay.invitation.invite.members.service.MemberRequestLocalService;
import com.liferay.portal.kernel.events.ActionException;
import com.liferay.portal.kernel.events.LifecycleAction;
import com.liferay.portal.kernel.events.LifecycleEvent;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.util.HttpComponentsUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.Validator;

import jakarta.servlet.http.HttpServletRequest;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Eduardo García
 */
@Component(
	property = "key=" + PropsKeys.LOGIN_EVENTS_POST,
	service = LifecycleAction.class
)
public class LoginPostAction implements LifecycleAction {

	@Override
	public void processLifecycleEvent(LifecycleEvent lifecycleEvent)
		throws ActionException {

		try {
			String memberRequestKey = _getMemberRequestKey(
				lifecycleEvent.getRequest());

			if (Validator.isNull(memberRequestKey)) {
				return;
			}

			User user = _portal.getUser(lifecycleEvent.getRequest());

			_memberRequestLocalService.updateMemberRequest(
				memberRequestKey, user.getUserId());
		}
		catch (Exception exception) {
			throw new ActionException(exception);
		}
	}

	private String _getMemberRequestKey(HttpServletRequest httpServletRequest) {
		String portletNamespace = _portal.getPortletNamespace(
			ParamUtil.getString(httpServletRequest, "p_p_id"));

		String memberRequestKey = ParamUtil.getString(
			httpServletRequest, portletNamespace.concat("key"));

		if (Validator.isNotNull(memberRequestKey)) {
			return memberRequestKey;
		}

		String redirect = ParamUtil.getString(httpServletRequest, "redirect");

		portletNamespace = _portal.getPortletNamespace(
			HttpComponentsUtil.getParameter(redirect, "p_p_id", false));

		return HttpComponentsUtil.getParameter(
			redirect, portletNamespace.concat("key"), false);
	}

	@Reference
	private MemberRequestLocalService _memberRequestLocalService;

	@Reference
	private Portal _portal;

}