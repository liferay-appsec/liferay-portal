/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.kernel.servlet;

import com.liferay.petra.io.unsync.UnsyncByteArrayOutputStream;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.upload.configuration.UploadServletRequestConfigurationProviderUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.PropsValues;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.InputStream;

/**
 * @author Jorge García Jiménez
 */
public class RequestBodyMaxSizeUtil {

	public static long getBatchRequestBodyMaxSize() {
		if (PropsValues.REQUEST_BODY_BATCH_MAX_SIZE > 0) {
			return PropsValues.REQUEST_BODY_BATCH_MAX_SIZE;
		}

		return UploadServletRequestConfigurationProviderUtil.getMaxSize();
	}

	public static long getRequestBodyMaxSize(
		HttpServletRequest httpServletRequest) {

		if (_isSignedIn(httpServletRequest)) {
			if (GetterUtil.getBoolean(
					httpServletRequest.getAttribute(
						WebKeys.REQUEST_BODY_MAX_SIZE_BATCH))) {

				return getBatchRequestBodyMaxSize();
			}

			return getSignedInRequestBodyMaxSize();
		}

		if (PropsValues.REQUEST_BODY_GUEST_MAX_SIZE > 0) {
			return PropsValues.REQUEST_BODY_GUEST_MAX_SIZE;
		}

		return 1024 * 1024;
	}

	public static long getSignedInRequestBodyMaxSize() {
		if (PropsValues.REQUEST_BODY_SIGNED_IN_MAX_SIZE > 0) {
			return PropsValues.REQUEST_BODY_SIGNED_IN_MAX_SIZE;
		}

		return UploadServletRequestConfigurationProviderUtil.getMaxSize();
	}

	public static boolean isRequestBodyMaxSizeExceeded(
		HttpServletRequest httpServletRequest) {

		return GetterUtil.getBoolean(
			httpServletRequest.getAttribute(
				WebKeys.REQUEST_BODY_MAX_SIZE_EXCEEDED));
	}

	public static byte[] read(HttpServletRequest httpServletRequest)
		throws IOException {

		return read(httpServletRequest, httpServletRequest.getInputStream());
	}

	public static byte[] read(
			HttpServletRequest httpServletRequest, InputStream inputStream)
		throws IOException {

		long requestBodyMaxSize = getRequestBodyMaxSize(httpServletRequest);

		if (httpServletRequest.getContentLengthLong() > requestBodyMaxSize) {
			_rejectRequest(httpServletRequest, requestBodyMaxSize);
		}

		UnsyncByteArrayOutputStream unsyncByteArrayOutputStream =
			new UnsyncByteArrayOutputStream();

		byte[] bytes = new byte[8192];
		int read = 0;

		while ((unsyncByteArrayOutputStream.size() <= requestBodyMaxSize) &&
			   ((read = inputStream.read(bytes)) != -1)) {

			unsyncByteArrayOutputStream.write(bytes, 0, read);
		}

		if (unsyncByteArrayOutputStream.size() > requestBodyMaxSize) {
			_rejectRequest(httpServletRequest, requestBodyMaxSize);
		}

		return unsyncByteArrayOutputStream.toByteArray();
	}

	private static boolean _isSignedIn(HttpServletRequest httpServletRequest) {
		PermissionChecker permissionChecker =
			PermissionThreadLocal.getPermissionChecker();

		if (permissionChecker != null) {
			return permissionChecker.isSignedIn();
		}

		HttpSession httpSession = httpServletRequest.getSession(false);

		if ((httpSession != null) &&
			(httpSession.getAttribute(WebKeys.USER_ID) != null)) {

			return true;
		}

		return false;
	}

	private static void _rejectRequest(
			HttpServletRequest httpServletRequest, long requestBodyMaxSize)
		throws IOException {

		httpServletRequest.setAttribute(
			WebKeys.REQUEST_BODY_MAX_SIZE_EXCEEDED, Boolean.TRUE);

		throw new IOException(
			StringBundler.concat(
				"Request body exceeds the maximum size of ", requestBodyMaxSize,
				" bytes"));
	}

}