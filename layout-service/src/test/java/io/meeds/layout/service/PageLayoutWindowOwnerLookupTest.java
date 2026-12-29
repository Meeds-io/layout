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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.addons.AddOnService;
import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.api.settings.SettingValue;
import org.exoplatform.commons.api.settings.data.Context;
import org.exoplatform.commons.api.settings.data.Scope;
import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.dao.PortletInstanceDAO;
import io.meeds.layout.entity.PortletInstanceEntity;
import io.meeds.layout.storage.PortletInstanceCategoryStorage;
import io.meeds.layout.storage.PortletInstanceLayoutStorage;
import io.meeds.layout.storage.PortletInstanceStorage;
import io.meeds.layout.storage.PortletStorage;
import io.meeds.social.translation.service.TranslationService;

import lombok.SneakyThrows;

/**
 * Counts what the page layout read asks the settings and the portlet
 * instances' table, through the real page layout service, portlet instance
 * service and storages: the portlet instance that owns a window is resolved
 * once per window.
 */
@SpringBootTest(classes = {
                            PageLayoutService.class,
                            PortletInstanceService.class,
                            PortletInstanceLayoutStorage.class,
                            PortletInstanceStorage.class,
})
public class PageLayoutWindowOwnerLookupTest {

  private static final PageKey PAGE_KEY = PageKey.parse("portal::test::counting");

  private static final String  USER     = "user";

  @MockitoBean
  private PageExtensionDataService pageExtensionDataService;

  @MockitoBean
  private SettingService                 settingService;

  @MockitoBean
  private PortletInstanceDAO             portletInstanceDAO;

  @MockitoBean
  private PortletStorage                 portletStorage;

  @MockitoBean
  private LayoutService                  layoutService;

  @MockitoBean
  private LayoutAclService               aclService;

  @MockitoBean
  private ContainerLayoutService         containerLayoutService;

  @MockitoBean
  private PageTemplateService            pageTemplateService;

  @MockitoBean
  private AddOnService                   addOnService;

  @MockitoBean
  private UserPortalConfigService        userPortalConfigService;

  @MockitoBean
  private ListenerService                listenerService;

  @MockitoBean
  private TranslationService             translationService;

  @MockitoBean
  private AttachmentService              attachmentService;

  @MockitoBean
  private LocaleConfigService            localeConfigService;

  @MockitoBean
  private PortletInstanceCategoryStorage portletInstanceCategoryStorage;

  @MockitoBean
  private PortletService                 portletService;

  @Autowired
  private PageLayoutService              pageLayoutService;

  @Test
  @SneakyThrows
  public void windowsNoPortletInstanceOwnsAreLookedUpOnceEach() {
    int windows = 5;
    mockPage(IntStream.rangeClosed(1, windows).mapToObj(String::valueOf).toList());

    ModelObject page = pageLayoutService.getPageLayout(PAGE_KEY, USER);

    assertEquals(windows, ((Container) ((Container) page).getChildren().get(0)).getChildren().size());
    verify(settingService, times(windows)).get(any(Context.class), any(Scope.class), anyString());
    verifyNoInteractions(portletInstanceDAO);
  }

  @Test
  @SneakyThrows
  public void windowOwnedByPortletInstanceIsResolvedOnce() {
    mockPage(List.of("3"));
    doReturn(SettingValue.create(2l)).when(settingService).get(any(Context.class), any(Scope.class), eq("3"));
    PortletInstanceEntity entity = new PortletInstanceEntity();
    entity.setId(2l);
    entity.setContentId("test/portlet");
    entity.setPermissions(List.of("member:/platform/users"));
    when(portletInstanceDAO.findById(2l)).thenReturn(Optional.of(entity));
    when(layoutService.getId(any())).thenReturn("test/portlet");
    when(aclService.hasPermission(USER, "member:/platform/users")).thenReturn(true);

    Application application = pageLayoutService.getPageApplicationLayout(PAGE_KEY, 3l, USER);

    assertEquals("3", application.getStorageId());
    verify(settingService, times(1)).get(any(Context.class), any(Scope.class), anyString());
    verify(portletInstanceDAO, times(1)).findById(2l);
  }

  private void mockPage(List<String> storageIds) {
    when(layoutService.getPage(PAGE_KEY)).thenAnswer(invocation -> newPage(storageIds));
    when(aclService.canViewPage(PAGE_KEY, USER)).thenReturn(true);
    when(aclService.canViewSite(PAGE_KEY.getSite(), USER)).thenReturn(true);
    when(aclService.hasAccessPermission(any(ModelObject.class), anyString())).thenReturn(true);
  }

  private Page newPage(List<String> storageIds) {
    Container container = new Container();
    ArrayList<ModelObject> windows = new ArrayList<>();
    storageIds.forEach(storageId -> {
      Application window = new Application(storageId);
      window.setState(new TransientApplicationState("test/portlet"));
      windows.add(window);
    });
    container.setChildren(windows);
    Page page = new Page();
    page.setChildren(new ArrayList<>(List.of(container)));
    return page;
  }

}
