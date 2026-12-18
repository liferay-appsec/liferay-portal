/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.servlet.filters.requestbodymaxsize;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.servlet.RequestBodyMaxSizeUtil;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.servlet.filters.BasePortalFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author Jorge García Jiménez
 * @author Alejandro Tardín
 */
public class RequestBodyMaxSizeFilter extends BasePortalFilter {

	@Override
	protected void processFilter(
			HttpServletRequest httpServletRequest,
			HttpServletResponse httpServletResponse, FilterChain filterChain)
		throws Exception {

		String contentType = httpServletRequest.getContentType();

		if ((contentType != null) &&
			contentType.startsWith(ContentTypes.MULTIPART_FORM_DATA)) {

			processFilter(
				RequestBodyMaxSizeFilter.class.getName(), httpServletRequest,
				httpServletResponse, filterChain);

			return;
		}

		long contentLength = httpServletRequest.getContentLengthLong();

		if (contentLength > 0) {
			long requestBodyMaxSize = Math.max(
				RequestBodyMaxSizeUtil.getRequestBodyBatchMaxSize(),
				RequestBodyMaxSizeUtil.getRequestBodySignedInMaxSize());

			if (contentLength > requestBodyMaxSize) {
				if (_log.isDebugEnabled()) {
					_log.debug(
						StringBundler.concat(
							"Request body exceeds the maximum size of ",
							requestBodyMaxSize, " bytes"));
				}

				httpServletResponse.setStatus(
					HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);

				return;
			}
		}

		RequestBodyMaxSizeHttpServletRequestWrapper
			requestBodyMaxSizeHttpServletRequestWrapper =
				new RequestBodyMaxSizeHttpServletRequestWrapper(
					httpServletRequest, httpServletResponse);

		try {
			processFilter(
				RequestBodyMaxSizeFilter.class.getName(),
				requestBodyMaxSizeHttpServletRequestWrapper,
				httpServletResponse, filterChain);
		}
		catch (Exception exception) {
			if (!requestBodyMaxSizeHttpServletRequestWrapper.
					isRequestBodyMaxSizeExceeded()) {

				throw exception;
			}
		}
	}

	private static final Log _log = LogFactoryUtil.getLog(
		RequestBodyMaxSizeFilter.class);

}