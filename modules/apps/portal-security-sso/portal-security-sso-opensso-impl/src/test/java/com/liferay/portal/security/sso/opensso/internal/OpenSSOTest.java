/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.security.sso.opensso.internal;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.json.JSONFactoryImpl;
import com.liferay.portal.kernel.cookies.CookiesManagerUtil;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.security.configuration.URLFetchSecurityCompanyConfiguration;
import com.liferay.portal.security.sso.opensso.configuration.OpenSSOConfiguration;
import com.liferay.portal.security.sso.opensso.constants.OpenSSOConfigurationKeys;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import jakarta.servlet.http.HttpServletRequest;

import java.io.OutputStream;

import java.net.HttpURLConnection;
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

import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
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

				Headers responseHeaders = httpExchange.getResponseHeaders();

				responseHeaders.add("Content-Type", ContentTypes.TEXT_PLAIN);

				if ((_redirectPathPrefix != null) &&
					path.startsWith(_redirectPathPrefix)) {

					responseHeaders.add(
						"Location", "/" + RandomTestUtil.randomString());

					httpExchange.sendResponseHeaders(
						HttpURLConnection.HTTP_MOVED_TEMP, -1);

					httpExchange.close();

					return;
				}

				String response = StringBundler.concat(
					"string=", _COOKIE_NAME, "\nboolean=true\n");

				if (path.endsWith("/identity/attributes")) {
					response = StringBundler.concat(
						"userdetails.attribute.name=", _ATTRIBUTE_NAME,
						"\nuserdetails.attribute.value=", _ATTRIBUTE_VALUE,
						"\n");
				}

				byte[] bytes = response.getBytes(StandardCharsets.UTF_8);

				httpExchange.sendResponseHeaders(
					HttpURLConnection.HTTP_OK, bytes.length);

				try (OutputStream outputStream =
						httpExchange.getResponseBody()) {

					outputStream.write(bytes);
				}
			});

		_httpServer.start();

		InetSocketAddress inetSocketAddress = _httpServer.getAddress();

		_serviceURL = "http://127.0.0.1:" + inetSocketAddress.getPort();

		Mockito.when(
			_configurationProvider.getCompanyConfiguration(
				Mockito.eq(URLFetchSecurityCompanyConfiguration.class),
				Mockito.anyLong())
		).thenReturn(
			_urlFetchSecurityCompanyConfiguration
		);

		Mockito.when(
			_configurationProvider.getConfiguration(
				Mockito.eq(OpenSSOConfiguration.class), Mockito.any())
		).thenReturn(
			_openSSOConfiguration
		);

		Mockito.when(
			_openSSOConfiguration.version()
		).thenReturn(
			OpenSSOConfigurationKeys.VERSION_OPENAM_12
		);

		ReflectionTestUtil.setFieldValue(
			_openSSOImpl, "_configurationProvider", _configurationProvider);
		ReflectionTestUtil.setFieldValue(
			_openSSOImpl, "_portal", Mockito.mock(Portal.class));

		_cookiesManagerUtilMockedStatic.when(
			() -> CookiesManagerUtil.getCookieValue(
				_COOKIE_NAME, _httpServletRequest)
		).thenReturn(
			RandomTestUtil.randomString()
		);
	}

	@After
	public void tearDown() {
		_cookiesManagerUtilMockedStatic.close();
		_httpServer.stop(0);
	}

	@Test
	@TestInfo("LPD-119991")
	public void testGetAttributes() throws Exception {
		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertEquals(
			HashMapBuilder.put(
				_ATTRIBUTE_NAME, _ATTRIBUTE_VALUE
			).build(),
			_openSSOImpl.getAttributes(_httpServletRequest, _serviceURL));
		Assert.assertEquals(
			Arrays.asList(
				"GET /identity/getCookieNameForToken",
				"GET /identity/getCookieNamesToForward",
				"POST /identity/attributes"),
			_requests);

		_requests.clear();

		_setUpURLFetchSecurityCompanyConfiguration(false);

		Assert.assertEquals(
			Collections.emptyMap(),
			_openSSOImpl.getAttributes(_httpServletRequest, _serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);

		_setUpURLFetchSecurityCompanyConfiguration(true);

		_redirectPathPrefix = "/identity/attributes";

		Assert.assertEquals(
			Collections.emptyMap(),
			_openSSOImpl.getAttributes(_httpServletRequest, _serviceURL));
		Assert.assertEquals(
			Arrays.asList("POST /identity/attributes"), _requests);
	}

	@Test
	@TestInfo("LPD-119991")
	public void testGetCookieNames() throws Exception {
		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertArrayEquals(
			new String[] {_COOKIE_NAME},
			_openSSOImpl.getCookieNames(_serviceURL));
		Assert.assertEquals(
			Arrays.asList(
				"GET /identity/getCookieNameForToken",
				"GET /identity/getCookieNamesToForward"),
			_requests);

		_requests.clear();

		_setUpURLFetchSecurityCompanyConfiguration(false);

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				OpenSSOImpl.class.getName(), LoggerTestUtil.WARN)) {

			String serviceURL =
				_serviceURL + "/" + RandomTestUtil.randomString();

			Assert.assertArrayEquals(
				new String[0], _openSSOImpl.getCookieNames(serviceURL));

			List<LogEntry> logEntries = logCapture.getLogEntries();

			LogEntry logEntry = logEntries.get(0);

			Assert.assertEquals(
				"Service URL " + serviceURL + " is not allowed",
				logEntry.getMessage());

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());
		}

		Assert.assertEquals(Collections.emptyList(), _requests);

		_setUpURLFetchSecurityCompanyConfiguration(true);

		_redirectPathPrefix = "/" + RandomTestUtil.randomString();

		Assert.assertArrayEquals(
			new String[0],
			_openSSOImpl.getCookieNames(_serviceURL + _redirectPathPrefix));
		Assert.assertEquals(
			Arrays.asList(
				"GET " + _redirectPathPrefix +
					"/identity/getCookieNameForToken",
				"GET " + _redirectPathPrefix +
					"/identity/getCookieNamesToForward"),
			_requests);
	}

	@Test
	@TestInfo("LPD-119991")
	public void testIsAuthenticated() throws Exception {
		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertTrue(
			_openSSOImpl.isAuthenticated(_httpServletRequest, _serviceURL));
		Assert.assertEquals(
			Arrays.asList(
				"GET /identity/getCookieNameForToken",
				"GET /identity/getCookieNamesToForward",
				"POST /identity/isTokenValid"),
			_requests);

		_requests.clear();

		_setUpURLFetchSecurityCompanyConfiguration(false);

		Assert.assertFalse(
			_openSSOImpl.isAuthenticated(_httpServletRequest, _serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);

		_setUpURLFetchSecurityCompanyConfiguration(true);

		_redirectPathPrefix = "/identity/isTokenValid";

		Assert.assertFalse(
			_openSSOImpl.isAuthenticated(_httpServletRequest, _serviceURL));
		Assert.assertEquals(
			Arrays.asList("POST /identity/isTokenValid"), _requests);

		Mockito.when(
			_openSSOConfiguration.version()
		).thenReturn(
			OpenSSOConfigurationKeys.VERSION_OPENAM_13
		);

		Http http = Mockito.mock(Http.class);

		Mockito.when(
			http.URLtoString(Mockito.any(Http.Options.class))
		).thenReturn(
			"{\"valid\": true}"
		);

		ReflectionTestUtil.setFieldValue(_openSSOImpl, "_http", http);

		ReflectionTestUtil.setFieldValue(
			_openSSOImpl, "_jsonFactory", new JSONFactoryImpl());

		Assert.assertTrue(
			_openSSOImpl.isAuthenticated(_httpServletRequest, _serviceURL));

		ArgumentCaptor<Http.Options> argumentCaptor = ArgumentCaptor.forClass(
			Http.Options.class);

		Mockito.verify(
			http
		).URLtoString(
			argumentCaptor.capture()
		);

		Http.Options options = argumentCaptor.getValue();

		Assert.assertFalse(options.isFollowRedirects());
		Assert.assertTrue(options.isPost());

		_cookiesManagerUtilMockedStatic.when(
			() -> CookiesManagerUtil.getCookieValue(
				_COOKIE_NAME, _httpServletRequest)
		).thenReturn(
			null
		);

		Mockito.clearInvocations(_configurationProvider);

		Assert.assertFalse(
			_openSSOImpl.isAuthenticated(_httpServletRequest, _serviceURL));

		Mockito.verify(
			_configurationProvider, Mockito.never()
		).getCompanyConfiguration(
			Mockito.eq(URLFetchSecurityCompanyConfiguration.class),
			Mockito.anyLong()
		);
	}

	@Test
	@TestInfo({"LPD-81903", "LPD-119993"})
	public void testIsValidServiceUrl() throws Exception {
		Assert.assertFalse(
			_openSSOImpl.isValidServiceUrl("http://localhost:8008/redirect"));

		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertTrue(_openSSOImpl.isValidServiceUrl(_serviceURL));
		Assert.assertEquals(
			Arrays.asList(
				"GET /identity/getCookieNameForToken",
				"GET /identity/getCookieNamesToForward"),
			_requests);

		_requests.clear();

		_setUpURLFetchSecurityCompanyConfiguration(false);

		Assert.assertFalse(_openSSOImpl.isValidServiceUrl(_serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);
	}

	@Test
	@TestInfo({"LPD-119991", "LPD-119993"})
	public void testIsValidUrl() throws Exception {
		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertTrue(_openSSOImpl.isValidUrl(_serviceURL));
		Assert.assertEquals(Arrays.asList("GET /"), _requests);

		_requests.clear();

		_redirectPathPrefix = "/" + RandomTestUtil.randomString();

		Assert.assertTrue(
			_openSSOImpl.isValidUrl(_serviceURL + _redirectPathPrefix));
		Assert.assertEquals(
			Arrays.asList("GET " + _redirectPathPrefix), _requests);

		_requests.clear();

		Assert.assertFalse(
			_openSSOImpl.isValidUrl(
				StringUtil.replaceFirst(_serviceURL, "http://", "ftp://")));
		Assert.assertEquals(Collections.emptyList(), _requests);

		_setUpURLFetchSecurityCompanyConfiguration(false);

		Assert.assertFalse(_openSSOImpl.isValidUrl(_serviceURL));
		Assert.assertEquals(Collections.emptyList(), _requests);

		Mockito.when(
			_urlFetchSecurityCompanyConfiguration.urlHostsAllowed()
		).thenReturn(
			new String[] {"127.0.0.1"}
		);

		_setUpURLFetchSecurityCompanyConfiguration(true);

		Assert.assertTrue(_openSSOImpl.isValidUrl(_serviceURL));
		Assert.assertEquals(Arrays.asList("GET /"), _requests);

		_requests.clear();

		Mockito.when(
			_urlFetchSecurityCompanyConfiguration.urlHostsAllowed()
		).thenReturn(
			new String[] {RandomTestUtil.randomString()}
		);

		Assert.assertFalse(_openSSOImpl.isValidUrl(_serviceURL));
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

	private static final String _ATTRIBUTE_NAME = RandomTestUtil.randomString();

	private static final String _ATTRIBUTE_VALUE =
		RandomTestUtil.randomString();

	private static final String _COOKIE_NAME = RandomTestUtil.randomString();

	private final ConfigurationProvider _configurationProvider = Mockito.mock(
		ConfigurationProvider.class);
	private final MockedStatic<CookiesManagerUtil>
		_cookiesManagerUtilMockedStatic = Mockito.mockStatic(
			CookiesManagerUtil.class);
	private HttpServer _httpServer;
	private final HttpServletRequest _httpServletRequest = Mockito.mock(
		HttpServletRequest.class);
	private final OpenSSOConfiguration _openSSOConfiguration = Mockito.mock(
		OpenSSOConfiguration.class);
	private final OpenSSOImpl _openSSOImpl = new OpenSSOImpl();
	private String _redirectPathPrefix;
	private final List<String> _requests = new CopyOnWriteArrayList<>();
	private String _serviceURL;
	private final URLFetchSecurityCompanyConfiguration
		_urlFetchSecurityCompanyConfiguration = Mockito.mock(
			URLFetchSecurityCompanyConfiguration.class);

}