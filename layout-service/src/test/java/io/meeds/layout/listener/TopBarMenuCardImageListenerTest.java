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
package io.meeds.layout.listener;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.PersistentApplicationState;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.serialize.model.SiteLayout;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.Event;
import org.exoplatform.services.listener.ListenerService;

import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.service.SiteLayoutService;
import io.meeds.layout.service.TopBarMenuCardImageService;

import lombok.SneakyThrows;

@ExtendWith(MockitoExtension.class)
class TopBarMenuCardImageListenerTest {

  private static final String         USER      = "john";

  private static final SiteKey        LIVE_KEY  = SiteKey.portal("live");

  private static final SiteKey        DRAFT_KEY = new SiteKey(PortalConfig.DRAFT, "portal_live_draft_john");

  @Mock
  private ListenerService             listenerService;

  @Mock
  private LayoutService               layoutService;

  @Mock
  private LayoutAclService           aclService;

  @Mock
  private TopBarMenuCardImageService  cardImageService;

  @InjectMocks
  private TopBarMenuCardImageListener listener;

  private PortalConfig                live;

  private PortalConfig                draft;

  @BeforeEach
  void setUp() {
    live = site(5l);
    draft = site(8l);
    Container banner = new Container();
    banner.setChildren(new ArrayList<>(List.of(window("1", "social/TopBarMenu", "menu"), window("2", "social/TopBarLogo", "other"), window("3", "social/TopBarMenu", "a:b"))));
    SiteLayout layout = new SiteLayout();
    layout.setChildren(new ArrayList<>(List.of(banner)));
    lenient().when(live.getType()).thenReturn(PortalConfig.PORTAL_TYPE);
    lenient().when(live.getName()).thenReturn("live");
    lenient().when(live.getPortalLayout()).thenReturn(layout);
    lenient().when(layoutService.getPortalConfig(LIVE_KEY)).thenReturn(live);
    lenient().when(layoutService.getPortalConfig(DRAFT_KEY)).thenReturn(draft);
  }

  @Test
  void listensToTheThreeEvents() {
    listener.init();
    verify(listenerService).addListener(SiteLayoutService.SITE_PUBLISHED_EVENT, listener);
    verify(listenerService).addListener(UserPortalConfigService.SITE_TEMPLATE_INSTANTIATED, listener);
    verify(listenerService).addListener(LayoutService.PORTAL_CONFIG_REMOVED, listener);
  }

  @Test
  void putsOnlineTheImagesOfThePublishersDraftForTheMenusWithAUsableName() {
    when(aclService.canEditSite(same(draft), eq(USER))).thenReturn(true);
    fire(SiteLayoutService.SITE_PUBLISHED_EVENT, USER, LIVE_KEY);
    verify(cardImageService).publishImages(8l, 5l, Set.of("menu"));
  }

  @Test
  void leavesTheImagesOnlineWhenThePublisherHasNoDraft() {
    when(layoutService.getPortalConfig(DRAFT_KEY)).thenReturn(null);
    lenient().when(aclService.canEditSite(nullable(PortalConfig.class), eq(USER))).thenReturn(true);
    fire(SiteLayoutService.SITE_PUBLISHED_EVENT, USER, LIVE_KEY);
    verifyNoInteractions(cardImageService);
  }

  @Test
  void leavesTheImagesOnlineWhenThePublisherMayNotEditTheDraft() {
    lenient().when(aclService.canEditSite(same(live), eq(USER))).thenReturn(true);
    fire(SiteLayoutService.SITE_PUBLISHED_EVENT, USER, LIVE_KEY);
    verifyNoInteractions(cardImageService);
  }

  @Test
  void copiesTheImagesToASiteMadeFromAnother() {
    fire(UserPortalConfigService.SITE_TEMPLATE_INSTANTIATED, LIVE_KEY, DRAFT_KEY);
    verify(cardImageService).copySiteImages(5l, 8l);
  }

  @Test
  void deletesTheImagesOfARemovedSite() {
    fire(LayoutService.PORTAL_CONFIG_REMOVED, null, site(6l));
    verify(cardImageService).deleteSiteImages(6l);
  }

  @Test
  void aFailureDoesNotReachTheWriteThatFiredTheEvent() {
    doThrow(new IllegalStateException("not copied")).when(cardImageService).copySiteImages(anyLong(), anyLong());
    assertDoesNotThrow(() -> fire(UserPortalConfigService.SITE_TEMPLATE_INSTANTIATED, LIVE_KEY, DRAFT_KEY));
  }

  @SneakyThrows
  private void fire(String name, Object source, Object data) {
    listener.onEvent(new Event<>(name, source, data));
  }

  private PortalConfig site(long id) {
    PortalConfig site = mock(PortalConfig.class);
    lenient().when(site.getId()).thenReturn(id);
    return site;
  }

  private Application window(String id, String contentId, String menuName) {
    Application window = new Application(id);
    PersistentApplicationState state = new PersistentApplicationState(id);
    window.setState(state);
    Portlet preferences = new Portlet();
    preferences.setValue(TopBarMenuPreferences.MENU_NAME, menuName);
    lenient().when(layoutService.getId(state)).thenReturn(contentId);
    lenient().when(layoutService.load(state)).thenReturn(preferences);
    return window;
  }

}
