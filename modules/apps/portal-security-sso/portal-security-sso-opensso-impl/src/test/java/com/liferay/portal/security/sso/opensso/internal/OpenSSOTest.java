/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.sso.opensso.internal;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.security.sso.OpenSSO;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.security.configuration.URLFetchSecurityCompanyConfiguration;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;

import java.net.InetSocketAddress;
import java.net.URI;

import java.nio.charset.StandardCharsets;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Lucas Miranda
 */
public class OpenSSOTest {

	@ClassRule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() throws Exception {
		_httpServer = HttpServer.create(
			new InetSocketAddress("127.0.0.1", 0), 0);

		_httpServer.createContext(
			"/",
			httpExchange -> {
				URI uri = httpExchange.getRequestURI();

				String path = uri.getPath();

				_requests.add(httpExchange.getRequestMethod() + " " + path);

				String response = StringBundler.concat(
					"string=", _COOKIE_NAME, "\nboolean=true\n");

				byte[] bytes = response.getBytes(StandardCharsets.UTF_8);

				Headers responseHeaders = httpExchange.getResponseHeaders();

				responseHeaders.add("Content-Type", "text/plain");

				httpExchange.sendResponseHeaders(200, bytes.length);

				try (OutputStream outputStream =
						httpExchange.getResponseBody()) {

					outputStream.write(bytes);
				}
			});

		_httpServer.start();

		InetSocketAddress inetSocketAddress = _httpServer.getAddress();

		_serviceURL = "http://127.0.0.1:" + inetSocketAddress.getPort();

		ConfigurationProvider configurationProvider = Mockito.mock(
			ConfigurationProvider.class);

		Mockito.when(
			configurationProvider.getCompanyConfiguration(
				Mockito.eq(URLFetchSecurityCompanyConfiguration.class),
				Mockito.anyLong())
		).thenReturn(
			_urlFetchSecurityCompanyConfiguration
		);

		ReflectionTestUtil.setFieldValue(
			_openSSO, "_configurationProvider", configurationProvider);
	}

	@After
	public void tearDown() {
		_httpServer.stop(0);
	}

	@Test
	@TestInfo({"LPD-81903", "LPD-119993"})
	public void testIsValidServiceUrl() throws Exception {
		Assert.assertFalse(
			_openSSO.isValidServiceUrl("http://localhost:8008/redirect"));

		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertTrue(_openSSO.isValidServiceUrl(_serviceURL));
		Assert.assertEquals(
			Arrays.asList(
				"GET /identity/getCookieNameForToken",
				"GET /identity/getCookieNamesToForward"),
			_requests);

		_requests.clear();

		_setUpURLFetchSecurityCompanyConfiguration(false);

		Assert.assertFalse(_openSSO.isValidServiceUrl(_serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);
	}

	@Test
	@TestInfo("LPD-119993")
	public void testIsValidUrl() throws Exception {
		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertTrue(_openSSO.isValidUrl(_serviceURL));
		Assert.assertEquals(Arrays.asList("GET /"), _requests);

		_requests.clear();

		Assert.assertFalse(
			_openSSO.isValidUrl(
				StringUtil.replaceFirst(_serviceURL, "http://", "ftp://")));
		Assert.assertEquals(Collections.emptyList(), _requests);

		_setUpURLFetchSecurityCompanyConfiguration(false);

		Assert.assertFalse(_openSSO.isValidUrl(_serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);

		_setUpURLFetchSecurityCompanyConfiguration(true);

		Mockito.when(
			_urlFetchSecurityCompanyConfiguration.urlHostsAllowed()
		).thenReturn(
			new String[] {"127.0.0.1"}
		);

		Assert.assertTrue(_openSSO.isValidUrl(_serviceURL));
		Assert.assertEquals(Arrays.asList("GET /"), _requests);

		_requests.clear();

		Mockito.when(
			_urlFetchSecurityCompanyConfiguration.urlHostsAllowed()
		).thenReturn(
			new String[] {RandomTestUtil.randomString()}
		);

		Assert.assertFalse(_openSSO.isValidUrl(_serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);
	}

	private void _setUpURLFetchSecurityCompanyConfiguration(
		boolean urlLocalNetworkAccessEnabled) {

		Mockito.when(
			_urlFetchSecurityCompanyConfiguration.urlLocalNetworkAccessEnabled()
		).thenReturn(
			urlLocalNetworkAccessEnabled
		);
	}

	private static final String _COOKIE_NAME = RandomTestUtil.randomString();

	private HttpServer _httpServer;
	private final OpenSSO _openSSO = new OpenSSOImpl();
	private final List<String> _requests = new CopyOnWriteArrayList<>();
	private String _serviceURL;
	private final URLFetchSecurityCompanyConfiguration
		_urlFetchSecurityCompanyConfiguration = Mockito.mock(
			URLFetchSecurityCompanyConfiguration.class);

}