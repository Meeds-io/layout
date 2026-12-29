/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.addons.AddOnService;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.container.xml.InitParams;
import org.exoplatform.container.xml.ValueParam;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PageBody;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.security.Identity;
import org.exoplatform.services.security.MembershipEntry;
import org.exoplatform.social.core.manager.IdentityManager;

/**
 * The page layout read wraps the page in the layout of the site whose id the
 * caller sends only when the caller may view that site: the real UserACL
 * decides, as it does for the site layout read. A site the caller may not
 * view is refused exactly as a site that does not exist, before it is merged
 * around the page or has its windows' preferences prepared.
 */
@SpringBootTest(classes = { PageLayoutService.class, LayoutAclService.class, PageLayoutSiteViewTest.AclConfiguration.class })
@ExtendWith(MockitoExtension.class)
public class PageLayoutSiteViewTest {

  private static final String     USERS            = "*:/platform/users";

  private static final String     CONTRIBUTORS     = "*:/platform/web-contributors";

  private static final PageKey    PAGE_KEY         = PageKey.parse("portal::test::home");

  private static final SiteKey    RESTRICTED_KEY   = SiteKey.portal("restricted");

  private static final SiteKey    SHARED_KEY       = SiteKey.portal("shared");

  private static final long       RESTRICTED_ID    = 7L;

  private static final long       SHARED_ID        = 8L;

  private static final long       MISSING_ID       = 99L;

  @MockitoBean
  private PageExtensionDataService pageExtensionDataService;

  @MockitoBean
  private LayoutService           layoutService;

  @MockitoBean
  private PageTemplateService     pageTemplateService;

  @MockitoBean
  private UserPortalConfigService userPortalConfigService;

  @MockitoBean
  private AddOnService            addOnService;

  @MockitoBean
  private ContainerLayoutService  containerLayoutService;

  @MockitoBean
  private PortletInstanceService  portletInstanceService;

  @MockitoBean
  private PortletService          portletService;

  @MockitoBean
  private ListenerService         listenerService;

  @MockitoBean
  private NavigationService       navigationService;

  @MockitoBean
  private IdentityManager         identityManager;

  @Autowired
  private UserACL                 userAcl;

  @Autowired
  private PageLayoutService       pageLayoutService;

  private Page                    page;

  @TestConfiguration
  static class AclConfiguration {
    @Bean
    UserACL userAcl() {
      InitParams params = new InitParams();
      ValueParam groups = new ValueParam();
      groups.setName("portal.administrator.groups");
      groups.setValue("/platform/administrators");
      params.addParameter(groups);
      ValueParam membershipType = new ValueParam();
      membershipType.setName("portal.administrator.mstype");
      membershipType.setValue("manager");
      params.addParameter(membershipType);
      return spy(new UserACL(params));
    }
  }

  @BeforeEach
  public void setUp() {
    doReturn(identity("viewer", "/platform/users", "member")).when(userAcl).getUserIdentity("viewer");
    doReturn(identity("editor", "/platform/web-contributors", "member")).when(userAcl).getUserIdentity("editor");
    doReturn(identity("admin", "/platform/administrators", "manager")).when(userAcl).getUserIdentity("admin");

    page = new Page("portal", "test", "home");
    page.setTitle("Home");
    page.setAccessPermissions(new String[] { USERS });
    page.setEditPermission(CONTRIBUTORS);
    page.setChildren(new ArrayList<>());
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);

    PortalConfig ownSite = new PortalConfig("portal", "test");
    ownSite.setAccessPermissions(new String[] { UserACL.EVERYONE });
    when(layoutService.getPortalConfig(PAGE_KEY.getSite())).thenReturn(ownSite);

    PortalConfig restricted = site("restricted", CONTRIBUTORS);
    when(layoutService.getPortalConfig(RESTRICTED_KEY)).thenReturn(restricted);
    when(layoutService.getPortalConfig(RESTRICTED_ID)).thenReturn(restricted);

    PortalConfig shared = site("shared", UserACL.EVERYONE);
    when(layoutService.getPortalConfig(SHARED_KEY)).thenReturn(shared);
    when(layoutService.getPortalConfig(SHARED_ID)).thenReturn(shared);
  }

  @Test
  public void siteTheCallerCannotViewIsRefusedAsMissingAndNothingOfItIsPrepared() {
    ObjectNotFoundException missing = assertThrows(ObjectNotFoundException.class,
                                                   () -> pageLayoutService.getPageLayout(PAGE_KEY, MISSING_ID, true, "viewer"));

    ObjectNotFoundException withImpersonation =
                                              assertThrows(ObjectNotFoundException.class,
                                                           () -> pageLayoutService.getPageLayout(PAGE_KEY,
                                                                                                 RESTRICTED_ID,
                                                                                                 true,
                                                                                                 "viewer"));
    ObjectNotFoundException withoutImpersonation =
                                                 assertThrows(ObjectNotFoundException.class,
                                                              () -> pageLayoutService.getPageLayout(PAGE_KEY,
                                                                                                    RESTRICTED_ID,
                                                                                                    false,
                                                                                                    "viewer"));
    ObjectNotFoundException withoutFlag = assertThrows(ObjectNotFoundException.class,
                                                       () -> pageLayoutService.getPageLayout(PAGE_KEY, RESTRICTED_ID, "viewer"));

    assertEquals(missing.getMessage().replace(String.valueOf(MISSING_ID), String.valueOf(RESTRICTED_ID)),
                 withImpersonation.getMessage());
    assertEquals(withImpersonation.getMessage(), withoutImpersonation.getMessage());
    assertEquals(withImpersonation.getMessage(), withoutFlag.getMessage());
    // No window of the refused site had its preferences prepared
    verifyNoInteractions(portletInstanceService, containerLayoutService);
  }

  @Test
  public void siteTheCallerMayViewWrapsThePage() throws Exception {
    ModelObject editorLayout = pageLayoutService.getPageLayout(PAGE_KEY, RESTRICTED_ID, true, "editor");
    assertWrapped(editorLayout, "restricted");
    // The preferences of the wrapping site's window are prepared
    verify(portletInstanceService).getApplicationPortletPreferences(any(Application.class));
  }

  @Test
  public void administratorWrapsThePageInARestrictedSite() throws Exception {
    assertWrapped(pageLayoutService.getPageLayout(PAGE_KEY, RESTRICTED_ID, "admin"), "restricted");
  }

  @Test
  public void pageOfAnotherSiteIsWrappedInASiteBothAreViewable() throws Exception {
    // The page belongs to the "test" site, the wrapping layout to the
    // "shared" one: both are viewable by the viewer, as when a page of one
    // site is rendered inside another
    assertWrapped(pageLayoutService.getPageLayout(PAGE_KEY, SHARED_ID, true, "viewer"), "shared");
  }

  @Test
  public void missingSiteIsStillRefused() {
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageLayout(PAGE_KEY, MISSING_ID, "editor"));
  }

  private void assertWrapped(ModelObject layout, String siteName) {
    assertNotNull(layout);
    Container wrapping = (Container) layout;
    assertEquals("layout of " + siteName, wrapping.getTemplate(), "The layout of the " + siteName + " site wraps the page");
    assertTrue(wrapping.getChildren()
                       .stream()
                       .anyMatch(child -> child == page),
               "The page layout stands where the page body of the " + siteName + " site was");
  }

  private PortalConfig site(String name, String accessPermission) {
    PortalConfig site = new PortalConfig("portal", name);
    site.setAccessPermissions(new String[] { accessPermission });
    site.setEditPermission(CONTRIBUTORS);
    Container layout = new Container();
    layout.setTemplate("layout of " + name);
    Application window = Application.createPortletApplication("window-" + name);
    window.setTitle("window of " + name);
    window.setAccessPermissions(new String[] { UserACL.EVERYONE });
    window.setState(new TransientApplicationState("layout/Window" + name));
    ArrayList<ModelObject> children = new ArrayList<>();
    children.add(window);
    children.add(new PageBody());
    layout.setChildren(children);
    site.setPortalLayout(layout);
    return site;
  }

  private Identity identity(String username, String group, String membershipType) {
    return new Identity(username, List.of(new MembershipEntry(group, membershipType)));
  }

}
