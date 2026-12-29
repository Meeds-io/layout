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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
import org.exoplatform.container.xml.InitParams;
import org.exoplatform.container.xml.ValueParam;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.security.Identity;
import org.exoplatform.services.security.MembershipEntry;
import org.exoplatform.social.core.manager.IdentityManager;

import io.meeds.portal.plugin.PagePermissionPlugin;

/**
 * On a site a page-rights plugin claims, layout's page writes need the
 * plugin's write answer on top of the edit permission, administrators
 * included, and its page reads follow the plugin's access answer: the real
 * UserACL decides, as for a typed address and the layout REST.
 */
@SpringBootTest(classes = { PageLayoutService.class, LayoutAclService.class, ClaimedPageWriteAccessTest.AclConfiguration.class })
@ExtendWith(MockitoExtension.class)
class ClaimedPageWriteAccessTest {

  private static final String     CLAIMED_SITE = "claimed";

  private static final PageKey    CLAIMED_PAGE = PageKey.parse("portal::claimed::page");

  private static final PageKey    OTHER_PAGE   = PageKey.parse("portal::other::page");

  private static final String     CONTRIBUTORS = "*:/platform/web-contributors";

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

  @Autowired
  private LayoutAclService        aclService;

  /**
   * One plugin for the class: the UserACL bean outlives a test, and a plugin
   * cannot be removed from it
   */
  private static final ClaimingPlugin PLUGIN     = new ClaimingPlugin();

  private final ClaimingPlugin    plugin       = PLUGIN;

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
  void setUp() {
    doReturn(identity("manager", "/platform/users", "member")).when(userAcl).getUserIdentity("manager");
    doReturn(identity("editor", "/platform/web-contributors", "member")).when(userAcl).getUserIdentity("editor");
    doReturn(identity("admin", "/platform/administrators", "manager")).when(userAcl).getUserIdentity("admin");
    when(layoutService.getPage(CLAIMED_PAGE)).thenAnswer(invocation -> page(CLAIMED_PAGE));
    when(layoutService.getPage(OTHER_PAGE)).thenAnswer(invocation -> page(OTHER_PAGE));
    plugin.managers.clear();
    plugin.writers.clear();
    if (!plugin.registered) {
      userAcl.addPagePermissionPlugin(plugin);
      plugin.registered = true;
    }
  }

  @Test
  void shouldRefuseTheWritesOfAClaimedPageWithoutThePluginsWriteAnswer() {
    plugin.managers.add("manager");

    assertTrue(aclService.canViewPage(CLAIMED_PAGE, "manager"));
    assertFalse(aclService.canEditPage(CLAIMED_PAGE, "manager"));
    assertFalse(aclService.canEditPage(CLAIMED_PAGE, "admin"));
    assertFalse(aclService.canEditPage(CLAIMED_PAGE, "editor"), "the page's edit expression is not asked on a claimed site");
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.clonePage(CLAIMED_PAGE, "manager"));
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.clonePage(CLAIMED_PAGE, "admin"));
    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.updatePageLayout(CLAIMED_PAGE.format(), page(CLAIMED_PAGE), false, "admin"));
    verify(layoutService, never()).save(any(PageContext.class), any(Page.class));
    verify(layoutService, never()).save(any(Page.class));
  }

  @Test
  void shouldWriteAClaimedPageOnThePluginsWriteAnswer() {
    plugin.managers.add("manager");
    plugin.writers.add("manager");
    plugin.writers.add("admin");

    assertTrue(aclService.canEditPage(CLAIMED_PAGE, "manager"));
    assertTrue(aclService.canEditPage(CLAIMED_PAGE, "admin"));
    assertFalse(aclService.canEditPage(CLAIMED_PAGE, "editor"), "the write answer needs the edit permission too");
  }

  @Test
  void shouldFollowThePluginsAccessAnswerOnAClaimedPage() {
    assertFalse(aclService.canViewPage(CLAIMED_PAGE, "editor"), "the page's access expression is not asked on a claimed site");
    assertTrue(aclService.canViewPage(CLAIMED_PAGE, "admin"));
  }

  @Test
  void shouldKeepTheExpressionsOnAnUnclaimedPage() throws Exception {
    assertTrue(aclService.canViewPage(OTHER_PAGE, "editor"));
    assertTrue(aclService.canEditPage(OTHER_PAGE, "editor"));
    assertFalse(aclService.canEditPage(OTHER_PAGE, "manager"));
    assertTrue(aclService.canEditPage(OTHER_PAGE, "admin"));
    pageLayoutService.clonePage(OTHER_PAGE, "editor");
    verify(layoutService).save(any(PageContext.class), any(Page.class));
  }

  private Identity identity(String username, String group, String membershipType) {
    return new Identity(username, List.of(new MembershipEntry(group, membershipType)));
  }

  private Page page(PageKey pageKey) {
    Page page = new Page(pageKey.getSite().getTypeName(), pageKey.getSite().getName(), pageKey.getName());
    page.setTitle("Page");
    page.setAccessPermissions(new String[] { UserACL.EVERYONE });
    page.setEditPermission(CONTRIBUTORS);
    page.setChildren(new ArrayList<>());
    return page;
  }

  /**
   * Claims the portal site {@code claimed}: its managers view and edit its
   * pages, and its writers may write them
   */
  private static class ClaimingPlugin implements PagePermissionPlugin {

    private final Set<String> managers = new HashSet<>();

    private final Set<String> writers  = new HashSet<>();

    private boolean           registered;

    @Override
    public boolean isClaimed(String siteType, String siteName) {
      return PortalConfig.PORTAL_TYPE.equals(siteType) && CLAIMED_SITE.equals(siteName);
    }

    @Override
    public boolean hasAccessPermission(PageKey pageKey, Identity identity) {
      return identity != null && managers.contains(identity.getUserId());
    }

    @Override
    public boolean hasEditPermission(PageKey pageKey, Identity identity) {
      return identity != null && managers.contains(identity.getUserId());
    }

    @Override
    public boolean hasWritePermission(PageKey pageKey, Identity identity) {
      return identity != null && writers.contains(identity.getUserId());
    }

    @Override
    public boolean hasContentEditPermission(PageKey pageKey, String contentType, String contentName, Identity identity) {
      return false;
    }
  }

}
