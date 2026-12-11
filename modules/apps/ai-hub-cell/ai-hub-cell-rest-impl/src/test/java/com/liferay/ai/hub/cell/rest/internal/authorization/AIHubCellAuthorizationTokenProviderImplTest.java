/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.ai.hub.cell.rest.internal.authorization;

import com.liferay.ai.hub.cell.configuration.AIHubCellConfiguration;
import com.liferay.ai.hub.cell.rest.internal.web.cache.AIHubCellAccessTokenWebCacheItem;
import com.liferay.ai.hub.cell.rest.internal.web.cache.AIHubCellUserTokenWebCacheItem;
import com.liferay.oauth.client.LocalOAuthClient;
import com.liferay.oauth2.provider.model.OAuth2Application;
import com.liferay.oauth2.provider.service.OAuth2ApplicationLocalService;
import com.liferay.oauth2.provider.service.OAuth2ApplicationScopeAliasesLocalService;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.VirtualHost;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.VirtualHostLocalService;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Test;

import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * @author Rafael Uen
 */
public class AIHubCellAuthorizationTokenProviderImplTest {

	@ClassRule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() throws Exception {
		Mockito.when(
			_aiHubCellConfiguration.serviceURL()
		).thenReturn(
			_SERVICE_URL
		);

		Mockito.when(
			_company.getCompanyId()
		).thenReturn(
			_COMPANY_ID
		);

		Mockito.when(
			_company.getVirtualHostname()
		).thenReturn(
			_VIRTUAL_HOSTNAME
		);

		CompanyLocalService companyLocalService = Mockito.mock(
			CompanyLocalService.class);

		Mockito.when(
			companyLocalService.getCompany(_COMPANY_ID)
		).thenReturn(
			_company
		);

		ConfigurationProvider configurationProvider = Mockito.mock(
			ConfigurationProvider.class);

		Mockito.when(
			configurationProvider.getCompanyConfiguration(
				AIHubCellConfiguration.class, _COMPANY_ID)
		).thenReturn(
			_aiHubCellConfiguration
		);

		OAuth2ApplicationLocalService oAuth2ApplicationLocalService =
			Mockito.mock(OAuth2ApplicationLocalService.class);

		Mockito.when(
			oAuth2ApplicationLocalService.
				getOAuth2ApplicationByExternalReferenceCode(
					"AI-HUB-CELL", _COMPANY_ID)
		).thenReturn(
			_oAuth2Application
		);

		Mockito.when(
			_oAuth2Application.getHomePageURL()
		).thenReturn(
			_HOME_PAGE_URL
		);

		Mockito.when(
			_oAuth2Application.getOAuth2ApplicationScopeAliasesId()
		).thenReturn(
			_SCOPE_ALIASES_ID
		);

		OAuth2ApplicationScopeAliasesLocalService
			oAuth2ApplicationScopeAliasesLocalService = Mockito.mock(
				OAuth2ApplicationScopeAliasesLocalService.class);

		Mockito.when(
			oAuth2ApplicationScopeAliasesLocalService.getScopeAliasesList(
				_SCOPE_ALIASES_ID)
		).thenReturn(
			_scopeAliases
		);

		Mockito.when(
			_portal.getPathContext()
		).thenReturn(
			StringPool.BLANK
		);

		Mockito.when(
			_portal.getPortalURL(
				Mockito.eq(_VIRTUAL_HOSTNAME), Mockito.anyInt(),
				Mockito.eq(false))
		).thenReturn(
			_PORTAL_URL
		);

		Mockito.when(
			_portal.getPortalURL(
				Mockito.eq(_VIRTUAL_HOSTNAME), Mockito.anyInt(),
				Mockito.eq(true))
		).thenReturn(
			_PORTAL_URL_SECURE
		);

		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl, "_companyLocalService",
			companyLocalService);
		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl, "_configurationProvider",
			configurationProvider);
		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl, "_localOAuthClient",
			_localOAuthClient);
		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl,
			"_oAuth2ApplicationLocalService", oAuth2ApplicationLocalService);
		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl,
			"_oAuth2ApplicationScopeAliasesLocalService",
			oAuth2ApplicationScopeAliasesLocalService);
		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl, "_portal", _portal);
		ReflectionTestUtil.setFieldValue(
			_aiHubCellAuthorizationTokenProviderImpl,
			"_virtualHostLocalService", _virtualHostLocalService);
	}

	@After
	public void tearDown() {
		_featureFlagManagerUtilMockedStatic.close();

		PropsUtil.set(PropsKeys.PORTAL_INSTANCE_PROTOCOL, null);
		PropsUtil.set(PropsKeys.WEB_SERVER_PROTOCOL, null);
	}

	@Test
	public void testGetAuthorizationTokenJSONObject() throws Exception {
		String accessToken = RandomTestUtil.randomString();
		String scope = RandomTestUtil.randomString();
		String userToken = RandomTestUtil.randomString();

		try (MockedStatic<AIHubCellAccessTokenWebCacheItem>
				aiHubCellAccessTokenWebCacheItemMockedStatic =
					Mockito.mockStatic(AIHubCellAccessTokenWebCacheItem.class);
			MockedStatic<AIHubCellUserTokenWebCacheItem>
				aiHubCellUserTokenWebCacheItemMockedStatic = Mockito.mockStatic(
					AIHubCellUserTokenWebCacheItem.class)) {

			aiHubCellAccessTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellAccessTokenWebCacheItem.get(
					_aiHubCellConfiguration, _COMPANY_ID)
			).thenReturn(
				JSONUtil.put(
					"access_token", accessToken
				).put(
					"scope", scope
				)
			);

			aiHubCellUserTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellUserTokenWebCacheItem.get(
					Collections.singletonList(_HOME_PAGE_URL),
					_localOAuthClient, _oAuth2Application, _USER_ID)
			).thenReturn(
				userToken
			);

			JSONObject jsonObject =
				_aiHubCellAuthorizationTokenProviderImpl.
					getAuthorizationTokenJSONObject(_COMPANY_ID, _USER_ID);

			Assert.assertEquals(
				accessToken, jsonObject.getString("accessToken"));
			Assert.assertEquals(scope, jsonObject.getString("scope"));
			Assert.assertEquals(
				_SERVICE_URL, jsonObject.getString("serviceURL"));
			Assert.assertEquals(userToken, jsonObject.getString("userToken"));
		}
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectForAnotherHost()
		throws Exception {

		String serviceURL = StringBundler.concat(
			"http://", RandomTestUtil.randomString(), ".", _VIRTUAL_HOSTNAME);

		Mockito.when(
			_aiHubCellConfiguration.serviceURL()
		).thenReturn(
			serviceURL
		);

		String accessToken = RandomTestUtil.randomString();
		String scope = RandomTestUtil.randomString();
		String userToken = RandomTestUtil.randomString();

		try (MockedStatic<AIHubCellAccessTokenWebCacheItem>
				aiHubCellAccessTokenWebCacheItemMockedStatic =
					Mockito.mockStatic(AIHubCellAccessTokenWebCacheItem.class);
			MockedStatic<AIHubCellUserTokenWebCacheItem>
				aiHubCellUserTokenWebCacheItemMockedStatic = Mockito.mockStatic(
					AIHubCellUserTokenWebCacheItem.class)) {

			aiHubCellAccessTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellAccessTokenWebCacheItem.get(
					_aiHubCellConfiguration, _COMPANY_ID)
			).thenReturn(
				JSONUtil.put(
					"access_token", accessToken
				).put(
					"scope", scope
				)
			);

			aiHubCellUserTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellUserTokenWebCacheItem.get(
					Collections.singletonList(_HOME_PAGE_URL),
					_localOAuthClient, _oAuth2Application, _USER_ID)
			).thenReturn(
				userToken
			);

			JSONObject jsonObject =
				_aiHubCellAuthorizationTokenProviderImpl.
					getAuthorizationTokenJSONObject(_COMPANY_ID, _USER_ID);

			Assert.assertEquals(
				accessToken, jsonObject.getString("accessToken"));
			Assert.assertEquals(scope, jsonObject.getString("scope"));
			Assert.assertEquals(serviceURL, jsonObject.getString("serviceURL"));
			Assert.assertEquals(userToken, jsonObject.getString("userToken"));
		}
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectForLocalHost()
		throws Exception {

		String serviceURL = StringBundler.concat(
			"http://", StringUtil.toUpperCase(_VIRTUAL_HOSTNAME), ":",
			RandomTestUtil.randomInt());

		Mockito.when(
			_aiHubCellConfiguration.serviceURL()
		).thenReturn(
			serviceURL
		);

		String userToken = RandomTestUtil.randomString();

		try (MockedStatic<AIHubCellAccessTokenWebCacheItem>
				aiHubCellAccessTokenWebCacheItemMockedStatic =
					Mockito.mockStatic(AIHubCellAccessTokenWebCacheItem.class);
			MockedStatic<AIHubCellUserTokenWebCacheItem>
				aiHubCellUserTokenWebCacheItemMockedStatic = Mockito.mockStatic(
					AIHubCellUserTokenWebCacheItem.class)) {

			aiHubCellUserTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellUserTokenWebCacheItem.get(
					Collections.singletonList(_HOME_PAGE_URL),
					_localOAuthClient, _oAuth2Application, _USER_ID)
			).thenReturn(
				userToken
			);

			JSONObject jsonObject =
				_aiHubCellAuthorizationTokenProviderImpl.
					getAuthorizationTokenJSONObject(_COMPANY_ID, _USER_ID);

			Assert.assertEquals(userToken, jsonObject.getString("accessToken"));
			Assert.assertEquals(
				StringUtil.merge(_scopeAliases, StringPool.SPACE),
				jsonObject.getString("scope"));
			Assert.assertEquals(serviceURL, jsonObject.getString("serviceURL"));
			Assert.assertEquals(userToken, jsonObject.getString("userToken"));

			aiHubCellAccessTokenWebCacheItemMockedStatic.verifyNoInteractions();
		}
	}

	@Test(expected = PortalException.class)
	public void testGetAuthorizationTokenJSONObjectForLocalHostWhenUserTokenIsMissing()
		throws Exception {

		Mockito.when(
			_aiHubCellConfiguration.serviceURL()
		).thenReturn(
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt())
		);

		try (MockedStatic<AIHubCellUserTokenWebCacheItem>
				aiHubCellUserTokenWebCacheItemMockedStatic = Mockito.mockStatic(
					AIHubCellUserTokenWebCacheItem.class)) {

			aiHubCellUserTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellUserTokenWebCacheItem.get(
					Collections.singletonList(_HOME_PAGE_URL),
					_localOAuthClient, _oAuth2Application, _USER_ID)
			).thenReturn(
				null
			);

			_aiHubCellAuthorizationTokenProviderImpl.
				getAuthorizationTokenJSONObject(_COMPANY_ID, _USER_ID);
		}
	}

	@Test(expected = PortalException.class)
	public void testGetAuthorizationTokenJSONObjectWhenAccessTokenIsMissing()
		throws Exception {

		try (MockedStatic<AIHubCellAccessTokenWebCacheItem>
				aiHubCellAccessTokenWebCacheItemMockedStatic =
					Mockito.mockStatic(
						AIHubCellAccessTokenWebCacheItem.class)) {

			aiHubCellAccessTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellAccessTokenWebCacheItem.get(
					_aiHubCellConfiguration, _COMPANY_ID)
			).thenReturn(
				null
			);

			_aiHubCellAuthorizationTokenProviderImpl.
				getAuthorizationTokenJSONObject(_COMPANY_ID, _USER_ID);
		}
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithMCPServerURL()
		throws Exception {

		String hostname =
			StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

		_mockVirtualHost(_COMPANY_ID, hostname);

		String mcpServerURL = _mockPortalURL(hostname, false) + "/o/mcp";

		String localServiceURL = StringBundler.concat(
			"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt());

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			false, Collections.singletonList(_HOME_PAGE_URL), mcpServerURL,
			localServiceURL);
		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			StringBundler.concat(
				"http://", RandomTestUtil.randomString(), ".com/o/mcp"),
			localServiceURL);
		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			_PORTAL_URL + "/o/mcp", localServiceURL);
		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			null, localServiceURL);
		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp", mcpServerURL),
			mcpServerURL, localServiceURL);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp", mcpServerURL),
			mcpServerURL, "http://" + RandomTestUtil.randomString() + ".com");
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithMCPServerURLOfAnotherCompany()
		throws Exception {

		String hostname =
			StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

		_mockVirtualHost(RandomTestUtil.randomLong(), hostname);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			StringBundler.concat(
				"http://", hostname, ":", RandomTestUtil.randomInt(), "/o/mcp"),
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithMCPServerURLOfAnotherPath()
		throws Exception {

		String hostname =
			StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

		_mockVirtualHost(_COMPANY_ID, hostname);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			_mockPortalURL(hostname, false) + "/o/mcp/" +
				RandomTestUtil.randomString(),
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithMCPServerURLOfAnotherPort()
		throws Exception {

		String hostname =
			StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

		_mockVirtualHost(_COMPANY_ID, hostname);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			_mockPortalURL(hostname, false) + "1/o/mcp",
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithMCPServerURLOfUpperCaseHostname()
		throws Exception {

		String hostname =
			StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

		VirtualHost virtualHost = _mockVirtualHost(_COMPANY_ID, hostname);

		String upperCaseHostname = StringUtil.toUpperCase(hostname);

		Mockito.when(
			_virtualHostLocalService.fetchVirtualHost(upperCaseHostname)
		).thenReturn(
			virtualHost
		);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			_mockPortalURL(upperCaseHostname, false) + "/o/mcp",
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithPortalInstanceProtocol()
		throws Exception {

		PropsUtil.set(PropsKeys.PORTAL_INSTANCE_PROTOCOL, Http.HTTPS);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp"),
			null,
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithSecureMCPServerURL()
		throws Exception {

		String hostname =
			StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

		_mockVirtualHost(_COMPANY_ID, hostname);

		String mcpServerURL = _mockPortalURL(hostname, true) + "/o/mcp";

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true,
			Arrays.asList(
				_HOME_PAGE_URL, _PORTAL_URL_SECURE + "/o/mcp",
				_PORTAL_URL + "/o/mcp", mcpServerURL),
			mcpServerURL,
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	@Test
	public void testGetAuthorizationTokenJSONObjectWithWebServerProtocol()
		throws Exception {

		PropsUtil.set(PropsKeys.WEB_SERVER_PROTOCOL, Http.HTTPS);

		String portalURL = _mockPortalURL(_VIRTUAL_HOSTNAME, true);

		_testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			true, Arrays.asList(_HOME_PAGE_URL, portalURL + "/o/mcp"), null,
			StringBundler.concat(
				"http://", _VIRTUAL_HOSTNAME, ":", RandomTestUtil.randomInt()));
	}

	private String _mockPortalURL(String hostname, boolean secure) {
		int port = RandomTestUtil.randomInt(1, 60000);

		Mockito.when(
			_portal.getPortalServerPort(secure)
		).thenReturn(
			port
		);

		Mockito.when(
			_portal.getPortalURL(
				Mockito.argThat(
					serverName -> StringUtil.equalsIgnoreCase(
						serverName, hostname)),
				Mockito.eq(port), Mockito.eq(secure))
		).thenAnswer(
			invocationOnMock -> StringBundler.concat(
				secure ? "https://" : "http://",
				invocationOnMock.getArgument(0, String.class), ":", port)
		);

		return StringBundler.concat(
			secure ? "https://" : "http://", hostname, ":", port);
	}

	private VirtualHost _mockVirtualHost(long companyId, String hostname) {
		VirtualHost virtualHost = Mockito.mock(VirtualHost.class);

		Mockito.when(
			virtualHost.getCompanyId()
		).thenReturn(
			companyId
		);

		Mockito.when(
			virtualHost.getHostname()
		).thenReturn(
			hostname
		);

		Mockito.when(
			_virtualHostLocalService.fetchVirtualHost(hostname)
		).thenReturn(
			virtualHost
		);

		return virtualHost;
	}

	private void _testGetAuthorizationTokenJSONObjectWithMCPServerURL(
			boolean enabled, List<String> expectedAudiences,
			String mcpServerURL, String serviceURL)
		throws Exception {

		Mockito.when(
			_aiHubCellConfiguration.serviceURL()
		).thenReturn(
			serviceURL
		);

		_featureFlagManagerUtilMockedStatic.when(
			() -> FeatureFlagManagerUtil.isEnabled(_COMPANY_ID, "LPD-63311")
		).thenReturn(
			enabled
		);

		try (MockedStatic<AIHubCellAccessTokenWebCacheItem>
				aiHubCellAccessTokenWebCacheItemMockedStatic =
					Mockito.mockStatic(AIHubCellAccessTokenWebCacheItem.class);
			MockedStatic<AIHubCellUserTokenWebCacheItem>
				aiHubCellUserTokenWebCacheItemMockedStatic = Mockito.mockStatic(
					AIHubCellUserTokenWebCacheItem.class)) {

			aiHubCellAccessTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellAccessTokenWebCacheItem.get(
					_aiHubCellConfiguration, _COMPANY_ID)
			).thenReturn(
				JSONUtil.put("access_token", RandomTestUtil.randomString())
			);

			String userToken = RandomTestUtil.randomString();

			aiHubCellUserTokenWebCacheItemMockedStatic.when(
				() -> AIHubCellUserTokenWebCacheItem.get(
					expectedAudiences, _localOAuthClient, _oAuth2Application,
					_USER_ID)
			).thenReturn(
				userToken
			);

			JSONObject jsonObject =
				_aiHubCellAuthorizationTokenProviderImpl.
					getAuthorizationTokenJSONObject(
						_COMPANY_ID, mcpServerURL, _USER_ID);

			Assert.assertEquals(userToken, jsonObject.getString("userToken"));
		}
	}

	private static final long _COMPANY_ID = RandomTestUtil.randomLong();

	private static final String _HOME_PAGE_URL =
		"http://" + RandomTestUtil.randomString();

	private static final String _PORTAL_URL =
		"http://" + RandomTestUtil.randomString();

	private static final String _PORTAL_URL_SECURE =
		"https://" + RandomTestUtil.randomString();

	private static final long _SCOPE_ALIASES_ID = RandomTestUtil.randomLong();

	private static final String _SERVICE_URL = RandomTestUtil.randomString();

	private static final long _USER_ID = RandomTestUtil.randomLong();

	private static final String _VIRTUAL_HOSTNAME =
		StringUtil.toLowerCase(RandomTestUtil.randomString()) + ".com";

	private static final List<String> _scopeAliases = Arrays.asList(
		RandomTestUtil.randomString(), RandomTestUtil.randomString());

	private final AIHubCellAuthorizationTokenProviderImpl
		_aiHubCellAuthorizationTokenProviderImpl =
			new AIHubCellAuthorizationTokenProviderImpl();
	private final AIHubCellConfiguration _aiHubCellConfiguration = Mockito.mock(
		AIHubCellConfiguration.class);
	private final Company _company = Mockito.mock(Company.class);
	private final MockedStatic<FeatureFlagManagerUtil>
		_featureFlagManagerUtilMockedStatic = Mockito.mockStatic(
			FeatureFlagManagerUtil.class);
	private final LocalOAuthClient _localOAuthClient = Mockito.mock(
		LocalOAuthClient.class);
	private final OAuth2Application _oAuth2Application = Mockito.mock(
		OAuth2Application.class);
	private final Portal _portal = Mockito.mock(Portal.class);
	private final VirtualHostLocalService _virtualHostLocalService =
		Mockito.mock(VirtualHostLocalService.class);

}