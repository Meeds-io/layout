/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.plugin.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.portal.pom.spi.portlet.Preference;
import org.exoplatform.services.security.ConversationState;
import org.exoplatform.services.security.Identity;
import org.exoplatform.social.core.space.model.Space;
import org.exoplatform.social.core.space.spi.SpaceService;

import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.plugin.PortletInstancePreferencePlugin;

@SpringBootTest(classes = {
  WelcomeMessagePortletInstancePreferencePlugin.class,
  SearchFieldPortletInstancePreferencePlugin.class,
  SpaceDirectoryPortletInstancePreferencePlugin.class,
})
class SettingNamePortletInstancePreferencePluginTest {

  @Autowired
  private List<PortletInstancePreferencePlugin> plugins;

  @MockitoBean
  private SpaceService                          spaceService;

  @Test
  void pluginsAreRegisteredForTheirPortlet() {
    assertEquals(List.of("SearchField", "SpacesList", "WelcomeMessage"),
                 plugins.stream().map(PortletInstancePreferencePlugin::getPortletName).sorted().toList());
  }

  @Test
  void copyKeepsTheSettingsWithoutTheSettingName() {
    List<PortletInstanceContext> copies = Arrays.asList(null,
                                                        new PortletInstanceContext(false, null),
                                                        new PortletInstanceContext(true, null),
                                                        new PortletInstanceContext(true, Map.of()),
                                                        new PortletInstanceContext(false, Map.of("draft", "false")));
    plugins.forEach(plugin -> copies.forEach(context -> assertEquals(Map.of("settings", "{}"), generate(plugin, context))));
  }

  @Test
  void siteDraftKeepsTheNameHiddenMessagesAreRecordedOn() {
    PortletInstanceContext draft = new PortletInstanceContext(false, Map.of(PortletInstanceContext.DRAFT_PROPERTY, "true"));
    plugins.forEach(plugin -> assertEquals(plugin.getPortletName().equals("SpacesList") ? Map.of("settings", "{}") :
                                                                                        Map.of("settings", "{}", "name", "Untitled-1"),
                                           generate(plugin, draft)));
  }

  @Test
  void searchFieldCopyDropsItsSpacesButKeepsItsOtherFilters() {
    PortletInstancePreferencePlugin searchField = plugins.stream()
                                                         .filter(plugin -> plugin.getPortletName().equals("SearchField"))
                                                         .findFirst()
                                                         .orElseThrow();
    String settings = "{\"spaceIds\":[3,5],\"contentTypes\":[\"notes\"]}";
    List<PortletInstanceContext> copies = Arrays.asList(null,
                                                        new PortletInstanceContext(false, null),
                                                        new PortletInstanceContext(true, null),
                                                        new PortletInstanceContext(true, Map.of()));
    copies.forEach(context -> {
      String copied = generate(searchField, context, settings).get("settings");
      assertTrue(copied.contains("\"spaceIds\":[]"), copied);
      assertTrue(copied.contains("\"notes\""), copied);
    });
    PortletInstanceContext draft = new PortletInstanceContext(false, Map.of(PortletInstanceContext.DRAFT_PROPERTY, "true"));
    assertEquals(settings, generate(searchField, draft, settings).get("settings"));
    assertEquals("{}", generate(searchField, null, "not json").get("settings"));
  }

  /** A copy keeps the spaces its author is a member of; a template is read by anyone, and keeps none */
  @Test
  void searchFieldCopyKeepsTheSpacesOfItsAuthor() {
    PortletInstancePreferencePlugin searchField = plugins.stream()
                                                         .filter(plugin -> plugin.getPortletName().equals("SearchField"))
                                                         .findFirst()
                                                         .orElseThrow();
    Space space = new Space();
    space.setId("3");
    when(spaceService.getSpaceById(3L)).thenReturn(space);
    when(spaceService.isMember(space, "mary")).thenReturn(true);
    String settings = "{\"spaceIds\":[3,5]}";
    ConversationState.setCurrent(new ConversationState(new Identity("mary")));
    try {
      assertTrue(generate(searchField, new PortletInstanceContext(false, null), settings).get("settings").contains("\"spaceIds\":[3]"));
      assertTrue(generate(searchField, new PortletInstanceContext(true, null), settings).get("settings").contains("\"spaceIds\":[]"));
    } finally {
      ConversationState.setCurrent(null);
    }
  }

  @Test
  void copyWithoutPreferencesIsEmpty() {
    plugins.forEach(plugin -> assertTrue(plugin.generatePreferences(null, null, new PortletInstanceContext()).isEmpty()));
  }

  private Map<String, String> generate(PortletInstancePreferencePlugin plugin, PortletInstanceContext context) {
    return generate(plugin, context, "{}");
  }

  private Map<String, String> generate(PortletInstancePreferencePlugin plugin, PortletInstanceContext context, String settings) {
    Portlet preferences = new Portlet(Map.of("name",
                                             new Preference("name", "Untitled-1", false),
                                             "settings",
                                             new Preference("settings", settings, false)));
    return plugin.generatePreferences(null, preferences, context)
                 .stream()
                 .collect(Collectors.toMap(PortletInstancePreference::getName, PortletInstancePreference::getValue));
  }

}
