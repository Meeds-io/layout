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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.ApplicationState;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.PersistentApplicationState;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.service.LayoutService;

import io.meeds.layout.model.LayoutWrite;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.util.TopBarMenuPreferencesValidator;

import lombok.SneakyThrows;

@SpringBootTest(classes = { SiteApplicationPreferencesService.class })
@ExtendWith(MockitoExtension.class)
public class SiteApplicationPreferencesServiceTest {

  private static final String   USER           = "john";

  private static final SiteKey  SITE_KEY       = new SiteKey(PortalConfig.DRAFT, "test_draft_john");

  private static final long     APPLICATION_ID = 5l;

  @MockitoBean
  private LayoutService         layoutService;

  @MockitoBean
  private LayoutAclService      aclService;

  @MockitoBean
  private TopBarMenuPreferencesWriter topBarMenuPreferencesWriter;

  @MockitoBean
  private TopBarMenuCardImageService topBarMenuCardImageService;

  @MockitoBean
  private ApplicationSettingsService applicationSettingsService;

  @Autowired
  private SiteApplicationPreferencesService service;

  private PortalConfig          portalConfig;

  @BeforeEach
  @SneakyThrows
  public void setUp() {
    portalConfig = new PortalConfig(PortalConfig.DRAFT, SITE_KEY.getName());
    Container banner = new Container();
    ArrayList<ModelObject> bannerChildren = new ArrayList<>();
    bannerChildren.add(window("social/PlatformLogo", "4"));
    bannerChildren.add(window("social/TopBarMenu", String.valueOf(APPLICATION_ID)));
    banner.setChildren(bannerChildren);
    Container layout = new Container();
    ArrayList<ModelObject> layoutChildren = new ArrayList<>();
    layoutChildren.add(banner);
    layout.setChildren(layoutChildren);
    portalConfig.setPortalLayout(layout);
    lenient().when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    lenient().when(aclService.canEditSite(portalConfig, USER)).thenReturn(true);
    lenient().when(applicationSettingsService.pathOf(any(), any())).thenCallRealMethod();
    lenient().when(applicationSettingsService.atPath(any(), any())).thenCallRealMethod();
    lenient().when(applicationSettingsService.runLocked(anyString(), anyLong(), any())).thenAnswer(invocation -> {
      LayoutWrite<?> write = invocation.getArgument(2);
      return write.run();
    });
  }

  @Test
  @SneakyThrows
  public void setsTheGivenPreferencesKeepingTheOthers() {
    Map<String, String> preferences = new HashMap<>();
    preferences.put("mobile", "MENU_BUTTON");
    preferences.put("onScroll", null);
    service.updatePreferences(SITE_KEY, APPLICATION_ID, preferences, Map.of(), USER);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<PortletInstancePreference>> values = ArgumentCaptor.forClass(List.class);
    verify(applicationSettingsService).runLocked(eq(String.valueOf(SITE_KEY)), eq(APPLICATION_ID), any());
    verify(topBarMenuPreferencesWriter).write(eq(portalConfig), any(), values.capture(), eq(Map.of()), eq(USER));
    Map<String, String> written = new HashMap<>();
    values.getValue().forEach(value -> written.put(value.getName(), value.getValue()));
    assertEquals(preferences, written);
  }

  @Test
  @SneakyThrows
  public void refusesAMissingSite() {
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(null);
    assertThrows(ObjectNotFoundException.class,
                 () -> service.updatePreferences(SITE_KEY, APPLICATION_ID, Map.of("mobile", "MENU_BUTTON"), Map.of(), USER));
    verifyNoWrite();
  }

  @Test
  @SneakyThrows
  public void refusesAUserWhoMayNotEditTheSiteBeforeCheckingTheValues() {
    when(aclService.canEditSite(portalConfig, USER)).thenReturn(false);
    assertThrows(IllegalAccessException.class,
                 () -> service.updatePreferences(SITE_KEY, APPLICATION_ID, Map.of("mobile", "DRAWER"), Map.of(), USER));
    verifyNoWrite();
  }

  @Test
  @SneakyThrows
  public void refusesAWindowTheSiteLayoutDoesNotHold() {
    assertThrows(ObjectNotFoundException.class,
                 () -> service.updatePreferences(SITE_KEY, 6l, Map.of("mobile", "MENU_BUTTON"), Map.of(), USER));
    verifyNoWrite();
  }

  @Test
  @SneakyThrows
  public void refusesAnApplicationWithoutAValidator() {
    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> service.updatePreferences(SITE_KEY,
                                                                                    4l,
                                                                                    Map.of("hAlign", "LEFT"),
                                                                                    Map.of(),
                                                                                    USER));
    assertEquals(SiteApplicationPreferencesService.NOT_CONFIGURABLE, refusal.getMessage());
    verifyNoWrite();
  }

  @Test
  @SneakyThrows
  public void refusesAValueTheTopBarMenuDoesNotAccept() {
    IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                    () -> service.updatePreferences(SITE_KEY,
                                                                                    APPLICATION_ID,
                                                                                    Map.of("mobile", "MENU_BUTTON",
                                                                                           "selectedItemColor", "red"),
                                                                                    Map.of(),
                                                                                    USER));
    assertEquals(TopBarMenuPreferencesValidator.INVALID_VALUE, refusal.getMessage());
    verifyNoWrite();
  }

  @Test
  @SneakyThrows
  public void refusesAnImageTheUserMayNotSaveBeforeAnyWrite() {
    Map<String, String> images = Map.of("solutions", "someone-else");
    doThrow(new IllegalArgumentException(TopBarMenuCardImageService.IMAGE_REFUSED)).when(topBarMenuCardImageService)
                                                                                  .checkUploads(images, USER);
    assertThrows(IllegalArgumentException.class,
                 () -> service.updatePreferences(SITE_KEY, APPLICATION_ID, Map.of(), images, USER));
    verifyNoWrite();
  }

  @SneakyThrows
  private void verifyNoWrite() {
    verify(topBarMenuPreferencesWriter, never()).write(any(), any(), any(), any(), any());
  }

  private Application window(String contentId, String storageId) {
    Application application = new Application(storageId);
    ApplicationState state = new PersistentApplicationState(storageId);
    application.setState(state);
    lenient().when(layoutService.getId(state)).thenReturn(contentId);
    return application;
  }

}
