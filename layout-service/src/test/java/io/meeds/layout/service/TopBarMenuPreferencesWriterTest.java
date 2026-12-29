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
package io.meeds.layout.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.PersistentApplicationState;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;

import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.model.LayoutWrite;
import io.meeds.layout.model.PortletInstancePreference;

import lombok.SneakyThrows;

@ExtendWith(MockitoExtension.class)
class TopBarMenuPreferencesWriterTest {

  private static final String         USER        = "john";

  private static final List<PortletInstancePreference> PREFERENCES = List.of(new PortletInstancePreference("mobile", "MENU_BUTTON"));

  private static final Map<String, String> IMAGES = Map.of("solutions", "upload1");

  @Mock
  private LayoutService               layoutService;

  @Mock
  private SiteLayoutService           siteLayoutService;

  @Mock
  private TopBarMenuCardImageService  cardImageService;

  @InjectMocks
  private TopBarMenuPreferencesWriter writer;

  private PortalConfig                site;

  private Application                 window;

  @BeforeEach
  @SneakyThrows
  void setUp() {
    site = new PortalConfig(PortalConfig.DRAFT, "draft");
    window = new Application("5");
    window.setState(new PersistentApplicationState("5"));
    lenient().doAnswer(invocation -> invocation.<LayoutWrite<Void>> getArgument(4).run())
             .when(cardImageService)
             .saveImages(anyLong(), anyString(), any(), any(), any());
  }

  @Test
  @SneakyThrows
  void namesTheMenuAtItsFirstSaveAndSavesItsImagesUnderThatName() {
    writer.write(site, window, PREFERENCES, IMAGES, USER);
    ArgumentCaptor<String> menuName = ArgumentCaptor.forClass(String.class);
    verify(cardImageService).saveImages(anyLong(), menuName.capture(), eq(IMAGES), eq(USER), any());
    assertTrue(menuName.getValue().matches("[0-9a-f]{32}"));
    verify(siteLayoutService).updateSiteApplicationPreferences(site.getSiteKey(),
                                                               5l,
                                                               List.of(PREFERENCES.get(0),
                                                                       new PortletInstancePreference(TopBarMenuPreferences.MENU_NAME,
                                                                                                     menuName.getValue())),
                                                               USER,
                                                               true);
  }

  @Test
  @SneakyThrows
  void keepsTheNameTheMenuHas() {
    Portlet stored = new Portlet();
    stored.setValue(TopBarMenuPreferences.MENU_NAME, "menu");
    when(layoutService.load(window.getState())).thenReturn(stored);
    writer.write(site, window, PREFERENCES, IMAGES, USER);
    verify(cardImageService).saveImages(anyLong(), eq("menu"), eq(IMAGES), eq(USER), any());
    verify(siteLayoutService).updateSiteApplicationPreferences(site.getSiteKey(), 5l, PREFERENCES, USER, true);
  }

  @Test
  @SneakyThrows
  void renamesAMenuWhoseNameTakesNoPlaceInAnImageKey() {
    Portlet stored = new Portlet();
    stored.setValue(TopBarMenuPreferences.MENU_NAME, "a:b");
    when(layoutService.load(window.getState())).thenReturn(stored);
    writer.write(site, window, PREFERENCES, IMAGES, USER);
    ArgumentCaptor<String> menuName = ArgumentCaptor.forClass(String.class);
    verify(cardImageService).saveImages(anyLong(), menuName.capture(), eq(IMAGES), eq(USER), any());
    assertTrue(menuName.getValue().matches("[0-9a-f]{32}"));
  }

  @Test
  @SneakyThrows
  void writesNoPreferenceWhenAnImageIsNotSaved() {
    doThrow(new IllegalStateException(TopBarMenuCardImageService.IMAGE_NOT_SAVED)).when(cardImageService)
                                                                                 .saveImages(anyLong(),
                                                                                             anyString(),
                                                                                             any(),
                                                                                             any(),
                                                                                             any());
    assertThrows(IllegalStateException.class, () -> writer.write(site, window, PREFERENCES, IMAGES, USER));
    verifyNoInteractions(siteLayoutService);
  }

}
