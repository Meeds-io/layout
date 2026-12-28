/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;

import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.service.ApplicationSettingsService;
import io.meeds.layout.service.LayoutAclService;

import lombok.SneakyThrows;

@SpringBootTest(classes = { TopBarMenuApplicationSettingsPlugin.class })
@ExtendWith(MockitoExtension.class)
public class TopBarMenuApplicationSettingsPluginTest {

  private static final String                 USER     = "john";

  private static final SiteKey                SITE_KEY = new SiteKey(PortalConfig.DRAFT, "test_draft_john");

  @MockitoBean
  private ApplicationSettingsService          applicationSettingsService;

  @MockitoBean
  private LayoutAclService                    aclService;

  @Autowired
  private TopBarMenuApplicationSettingsPlugin plugin;

  private ApplicationSettingsContext          context;

  @BeforeEach
  public void setUp() {
    Map<String, String> preferences = new HashMap<>();
    preferences.put("mobile", "MENU_BUTTON");
    preferences.put("showIconsInTopBar", "true");
    preferences.put(ApplicationSettingsService.OWNER_PREFERENCE, "5");
    context = new ApplicationSettingsContext(5l,
                                             "social/TopBarMenu",
                                             preferences,
                                             true,
                                             true,
                                             null,
                                             SITE_KEY,
                                             null,
                                             0l,
                                             USER);
    lenient().when(aclService.canEditSite(SITE_KEY, USER)).thenReturn(true);
  }

  @Test
  public void registersItselfForTheTopBarMenuInASiteContainer() {
    verify(applicationSettingsService).addPlugin(plugin);
    assertEquals("TopBarMenu", plugin.getPortletName());
    assertTrue(plugin.isConfigurableInSiteContainer());
    @SuppressWarnings("unchecked")
    Map<String, Object> properties = (Map<String, Object>) plugin.getSettingsSchema().get("properties");
    assertEquals(List.of("LINE", "BACKGROUND", "TEXT"), ((Map<?, ?>) properties.get("selectedItemStyle")).get("enum"));
    assertEquals("boolean", ((Map<?, ?>) properties.get("showIconsInSubmenus")).get("type"));
    assertEquals(List.of("LIST", "COLUMNS"), ((Map<?, ?>) properties.get("submenus")).get("enum"));
    assertEquals("string", ((Map<?, ?>) properties.get("submenuColumns")).get("type"));
    assertEquals(11, properties.size());
  }

  @Test
  public void readsTheStoredDisplayOptionsOnly() {
    Map<String, Object> settings = plugin.read(context);
    assertEquals(Map.of("mobile", "MENU_BUTTON", "showIconsInTopBar", true), settings);
    context.setPreferences(Map.of(ApplicationSettingsService.OWNER_PREFERENCE, "5"));
    assertNull(plugin.read(context));
  }

  @Test
  @SneakyThrows
  public void appliesTheSettingsAsPreferencesAnEmptyTextRemovingOne() {
    Map<String, Object> settings = new LinkedHashMap<>();
    settings.put("onScroll", "");
    settings.put("showDescriptionsInSubmenus", true);
    settings.put("openSubmenusOn", "CLICK");
    settings.put("submenus", "COLUMNS");
    settings.put("submenuColumns", "{\"product\":{\"overview\":2}}");
    plugin.validate(context, settings);
    plugin.apply(context, settings);
    Map<String, String> expected = new LinkedHashMap<>();
    expected.put("onScroll", null);
    expected.put("showDescriptionsInSubmenus", "true");
    expected.put("openSubmenusOn", "CLICK");
    expected.put("submenus", "COLUMNS");
    expected.put("submenuColumns", "{\"product\":{\"overview\":2}}");
    verify(applicationSettingsService).updatePreferences(context, expected);
  }

  @Test
  @SneakyThrows
  public void refusesAValueTheDrawerWouldNotSend() {
    assertRefused("selectedItemColor", "javascript:alert(1)");
    assertRefused("selectedItemColor", "#abcde");
    assertRefused("alignment", "LEFT");
    assertRefused("submenus", "GRID");
    assertRefused("submenuColumns", "{\"product\":{\"overview\":3}}");
    assertRefused("submenuColumns", Map.of("product", Map.of("overview", 2)));
    assertRefused("showIconsInTopBar", "true");
    assertRefused("mobile", true);
    assertRefused("cardUrl", "https://meeds.io");
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  @Test
  @SneakyThrows
  public void refusesAUserWhoMayNotEditTheSite() {
    when(aclService.canEditSite(SITE_KEY, USER)).thenReturn(false);
    Map<String, Object> settings = Map.of("mobile", "MENU_BUTTON");
    assertThrows(IllegalAccessException.class, () -> plugin.validate(context, settings));
    assertThrows(IllegalAccessException.class, () -> plugin.apply(context, settings));
    verify(applicationSettingsService, never()).updatePreferences(any(), any());
  }

  @SneakyThrows
  private void assertRefused(String option, Object value) {
    Map<String, Object> settings = Map.of(option, value);
    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class, () -> plugin.validate(context, settings));
    assertEquals(String.format(ApplicationSettingsService.VALUE_NOT_ACCEPTED, option), refusal.getMessage());
    assertThrows(IllegalArgumentException.class, () -> plugin.apply(context, settings));
  }

}
