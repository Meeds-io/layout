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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.addons.AddOnService;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.storage.PortletInstanceCategoryStorage;
import io.meeds.layout.storage.PortletInstanceLayoutStorage;
import io.meeds.layout.storage.PortletInstanceStorage;
import io.meeds.social.translation.service.TranslationService;

import lombok.SneakyThrows;

/**
 * Reads the page that holds the windows of the portlet instances through the
 * page layout service and the portlet instance service together, over real
 * page models: the window of a portlet instance is read with the current
 * permissions of that portlet instance, a window no portlet instance owns
 * with its own.
 */
@SpringBootTest(classes = { PageLayoutService.class, PortletInstanceService.class })
public class PageLayoutPortletInstanceWindowTest {

  private static final PageKey PORTLET_EDITOR_PAGE = PageKey.parse("portal::global::_portletEditor");

  private static final String  KEPT_GROUP          = "member:/platform/kept";

  private static final String  ADDED_GROUP         = "member:/platform/added";

  private static final String  REMOVED_GROUP       = "member:/platform/removed";

  private static final String  OWNED_WINDOW        = "3";

  private static final String  OTHER_WINDOW        = "4";

  private static final String  KEPT_USER           = "kept";

  private static final String  ADDED_USER          = "added";

  private static final String  REMOVED_USER        = "removed";

  private static final Map<String, String> USER_GROUPS = Map.of(KEPT_USER,
                                                                KEPT_GROUP,
                                                                ADDED_USER,
                                                                ADDED_GROUP,
                                                                REMOVED_USER,
                                                                REMOVED_GROUP);

  @MockitoBean
  private PageExtensionDataService pageExtensionDataService;

  @MockitoBean
  private LayoutService                    layoutService;

  @MockitoBean
  private LayoutAclService                 aclService;

  @MockitoBean
  private ContainerLayoutService           containerLayoutService;

  @MockitoBean
  private PageTemplateService              pageTemplateService;

  @MockitoBean
  private AddOnService                     addOnService;

  @MockitoBean
  private UserPortalConfigService          userPortalConfigService;

  @MockitoBean
  private ListenerService                  listenerService;

  @MockitoBean
  private TranslationService               translationService;

  @MockitoBean
  private AttachmentService                attachmentService;

  @MockitoBean
  private LocaleConfigService              localeConfigService;

  @MockitoBean
  private PortletInstanceCategoryStorage   portletInstanceCategoryStorage;

  @MockitoBean
  private PortletInstanceStorage           portletInstanceStorage;

  @MockitoBean
  private PortletInstanceLayoutStorage     portletInstanceLayoutStorage;

  @MockitoBean
  private PortletService                   portletService;

  @Autowired
  private PageLayoutService                pageLayoutService;

  @Test
  @SneakyThrows
  public void windowOfPortletInstanceIsRefusedToAGroupItNoLongerAdmits() {
    // The stored window still holds the group the portlet instance removed
    mockPortletEditorPage(new String[] { REMOVED_GROUP, KEPT_GROUP }, new String[] { REMOVED_GROUP, KEPT_GROUP });
    mockPortletInstance(KEPT_GROUP);

    assertThrows(ObjectNotFoundException.class,
                 () -> pageLayoutService.getPageApplicationLayout(PORTLET_EDITOR_PAGE,
                                                                  Long.parseLong(OWNED_WINDOW),
                                                                  REMOVED_USER));
    // The whole page read answers alike, and a window no portlet instance owns keeps its own check
    List<ModelObject> windows = windowsOf(pageLayoutService.getPageLayout(PORTLET_EDITOR_PAGE, REMOVED_USER));
    assertEquals(List.of(OTHER_WINDOW), storageIdsOf(windows));
    assertArrayEquals(new String[] { REMOVED_GROUP, KEPT_GROUP }, ((Application) windows.get(0)).getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void windowOfPortletInstanceIsServedToAGroupAddedLater() {
    // The stored window predates the group the portlet instance now admits
    mockPortletEditorPage(new String[] { KEPT_GROUP }, new String[] { KEPT_GROUP });
    mockPortletInstance(KEPT_GROUP, ADDED_GROUP);

    Application window = pageLayoutService.getPageApplicationLayout(PORTLET_EDITOR_PAGE,
                                                                    Long.parseLong(OWNED_WINDOW),
                                                                    ADDED_USER);
    assertEquals(OWNED_WINDOW, window.getStorageId());
    assertArrayEquals(new String[] { KEPT_GROUP, ADDED_GROUP }, window.getAccessPermissions());

    // The whole page read answers alike, and a window no portlet instance owns keeps its own check
    List<ModelObject> windows = windowsOf(pageLayoutService.getPageLayout(PORTLET_EDITOR_PAGE, ADDED_USER));
    assertEquals(List.of(OWNED_WINDOW), storageIdsOf(windows));
    assertArrayEquals(new String[] { KEPT_GROUP, ADDED_GROUP }, ((Application) windows.get(0)).getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void windowNoPortletInstanceOwnsKeepsItsOwnPermissions() {
    mockPortletEditorPage(new String[] { KEPT_GROUP }, new String[] { KEPT_GROUP, REMOVED_GROUP });
    mockPortletInstance(KEPT_GROUP, ADDED_GROUP);

    Application window = pageLayoutService.getPageApplicationLayout(PORTLET_EDITOR_PAGE,
                                                                    Long.parseLong(OTHER_WINDOW),
                                                                    REMOVED_USER);
    assertEquals(OTHER_WINDOW, window.getStorageId());
    assertArrayEquals(new String[] { KEPT_GROUP, REMOVED_GROUP }, window.getAccessPermissions());
    assertThrows(ObjectNotFoundException.class,
                 () -> pageLayoutService.getPageApplicationLayout(PORTLET_EDITOR_PAGE,
                                                                  Long.parseLong(OTHER_WINDOW),
                                                                  ADDED_USER));
  }

  /**
   * Stubs the page of the windows of the portlet instances, with the window
   * 3 owned by the portlet instance 2, and the window 4 owned by none. A user
   * is admitted by a permission when it is the group the user belongs to. The
   * page is built again at each read, as the storage does.
   */
  private void mockPortletEditorPage(String[] ownedWindowPermissions, String[] otherWindowPermissions) {
    when(layoutService.getPage(PORTLET_EDITOR_PAGE)).thenAnswer(invocation -> newPage(ownedWindowPermissions,
                                                                                      otherWindowPermissions));
    when(layoutService.getId(any())).thenReturn("test/portlet");
    when(portletInstanceLayoutStorage.getApplicationPortletName(any(Application.class))).thenReturn("portlet");
    when(aclService.canViewPage(PORTLET_EDITOR_PAGE, REMOVED_USER)).thenReturn(true);
    when(aclService.canViewPage(PORTLET_EDITOR_PAGE, ADDED_USER)).thenReturn(true);
    when(aclService.canViewPage(PORTLET_EDITOR_PAGE, KEPT_USER)).thenReturn(true);
    when(aclService.canViewSite(SiteKey.portal("global"), REMOVED_USER)).thenReturn(true);
    when(aclService.canViewSite(SiteKey.portal("global"), ADDED_USER)).thenReturn(true);
    when(aclService.canViewSite(SiteKey.portal("global"), KEPT_USER)).thenReturn(true);
    when(aclService.hasAccessPermission(any(ModelObject.class), anyString())).thenReturn(true);
    when(aclService.hasAccessPermission(any(Application.class), anyString())).thenAnswer(invocation -> {
      Application application = invocation.getArgument(0);
      String group = USER_GROUPS.get(invocation.<String> getArgument(1));
      return Arrays.asList(application.getAccessPermissions()).contains(group);
    });
    when(aclService.hasPermission(anyString(), anyString())).thenAnswer(invocation -> USER_GROUPS.get(invocation.<String> getArgument(0))
                                                                                                 .equals(invocation.getArgument(1)));
  }

  private void mockPortletInstance(String... permissions) {
    PortletInstance portletInstance = new PortletInstance(2l,
                                                          "name",
                                                          "description",
                                                          5l,
                                                          "test/portlet",
                                                          0,
                                                          List.of(new PortletInstancePreference("prefName", "prefValue")),
                                                          7l,
                                                          List.of(permissions),
                                                          List.of("edit"),
                                                          true,
                                                          false,
                                                          false,
                                                          false);
    when(portletInstanceStorage.getPortletInstance(2)).thenReturn(portletInstance);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(Long.parseLong(OWNED_WINDOW))).thenReturn(2l);
    when(portletInstanceLayoutStorage.getApplicationPortletInstanceId(Long.parseLong(OTHER_WINDOW))).thenReturn(0l);
  }

  private Page newPage(String[] ownedWindowPermissions, String[] otherWindowPermissions) {
    Container container = new Container();
    container.setTemplate("nop");
    container.setChildren(new ArrayList<>(List.of(newWindow(OWNED_WINDOW, ownedWindowPermissions),
                                                  newWindow(OTHER_WINDOW, otherWindowPermissions))));
    Page page = new Page();
    page.setChildren(new ArrayList<>(List.of(container)));
    return page;
  }

  private Application newWindow(String storageId, String[] storedPermissions) {
    Application window = new Application(storageId);
    window.setState(new TransientApplicationState("test/portlet"));
    window.setAccessPermissions(storedPermissions);
    return window;
  }

  private List<ModelObject> windowsOf(ModelObject page) {
    return ((Container) ((Container) page).getChildren().get(0)).getChildren();
  }

  private List<String> storageIdsOf(List<ModelObject> windows) {
    return windows.stream().map(ModelObject::getStorageId).toList();
  }

}
