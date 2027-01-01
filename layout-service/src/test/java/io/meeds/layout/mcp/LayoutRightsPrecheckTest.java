/*
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2027 Meeds Association contact@meeds.io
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
package io.meeds.layout.mcp;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.navigation.NodeData;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.exoplatform.social.core.space.model.Space;
import org.exoplatform.social.core.space.spi.SpaceService;

import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.service.SiteLayoutService;
import io.meeds.mcp.server.util.McpToolRights;

/**
 * A change of a site, a menu or a layout its user has no right to make is
 * refused before they are asked to approve it (EXO-98516).
 */
@ExtendWith(MockitoExtension.class)
class LayoutRightsPrecheckTest {

  private static final String  USER     = "samuel";

  private static final String  GROUP    = "/spaces/sales";

  private static final SiteKey SITE_KEY = SiteKey.group(GROUP);

  private static final String  PAGE_REF = "group::/spaces/sales::home";

  @Mock
  private LayoutAclService     aclService;

  @Mock
  private SiteLayoutService    siteLayoutService;

  @Mock
  private LayoutService        layoutService;

  @Mock
  private NavigationService    navigationService;

  @Mock
  private SpaceService         spaceService;

  @Mock
  private NodeData             node;

  @InjectMocks
  private LayoutRightsPrecheck precheck;

  private PortalConfig         site;

  @BeforeEach
  void setUp() throws Exception {
    site = new PortalConfig(PortalConfig.GROUP_TYPE, GROUP);
    site.setLabel("sales site");
    site.setEditPermission("manager:" + GROUP);
    Space space = new Space();
    space.setDisplayName("Sales");
    lenient().when(siteLayoutService.getSite(5L, USER)).thenReturn(site);
    lenient().when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    lenient().when(navigationService.getNodeById(7L)).thenReturn(node);
    lenient().when(node.getSiteKey()).thenReturn(SITE_KEY);
    lenient().when(spaceService.getSpaceByGroupId(GROUP)).thenReturn(space);
    lenient().when(spaceService.canViewSpace(any(), anyString())).thenReturn(true);
  }

  /** The tools it checks, and no other: reading and drafting stay as they are. */
  @Test
  void checksTheRightsOfTheSevenTools() {
    for (String tool : new String[] { "create_site", "update_site", "delete_site", "create_page", "update_page", "delete_page",
                                      "publish_layout" }) {
      assertTrue(precheck.supports(tool), tool);
      assertTrue(precheck.checksRights(tool), tool);
    }
    assertFalse(precheck.supports("list_site_pages"));
    assertFalse(precheck.checksRights("list_site_pages"));
    assertFalse(precheck.supports(null));
  }

  /** With the right, nothing is refused. Mutants: each right inverted. */
  @Test
  void letsThroughWhoHasTheRight() {
    when(aclService.canAddSite(USER)).thenReturn(true);
    when(aclService.canEditSite(SITE_KEY, USER)).thenReturn(true);
    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(true);
    assertDoesNotThrow(() -> precheck.check("create_site", Map.of("name", "a"), USER));
    assertDoesNotThrow(() -> precheck.check("update_site", Map.of("siteId", 5), USER));
    assertDoesNotThrow(() -> precheck.check("delete_site", Map.of("siteId", "5"), USER));
    assertDoesNotThrow(() -> precheck.check("publish_layout", Map.of("siteId", 5L), USER));
    assertDoesNotThrow(() -> precheck.check("create_page", Map.of("siteId", 5), USER));
    assertDoesNotThrow(() -> precheck.check("delete_page", Map.of("nodeId", 7), USER));
  }

  /** Creating a site names an administrator. */
  @Test
  void creatingASiteNamesAnAdministrator() {
    assertEquals(notAllowed("create a site", "An administrator"),
                 refusal("create_site", Map.of("name", "a")));
  }

  /** The site's own right is read for the site, the menu's for its menu. */
  @Test
  void aSiteAndItsMenuHaveTheirOwnRight() {
    lenient().when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(true);
    assertTrue(refusal("update_site", Map.of("siteId", 5)).contains("change or delete the space 'Sales'"));
    assertDoesNotThrow(() -> precheck.check("create_page", Map.of("siteId", 5), USER));
  }

  /** Who can is the role the site's permission gives, never a person. */
  @ParameterizedTest
  @ValueSource(strings = { "create_page", "update_page", "delete_page" })
  void theMenuOfASpaceNamesItsManagers(String tool) {
    lenient().when(aclService.canViewSite(SITE_KEY, USER)).thenReturn(true);
    String expected = notAllowed("change the menu of the space 'Sales'",
                                                                 "A manager of the space 'Sales', or an administrator,");
    assertEquals(expected, refusal(tool, Map.of("siteId", 5, "nodeId", 7)));

    // the managers aren't the ones it names
    site.setEditPermission("publisher:" + GROUP);
    assertTrue(refusal(tool, Map.of("siteId", 5, "nodeId", 7)).contains("An administrator can."));
    site.setEditPermission("*:/platform/administrators");
    assertTrue(refusal(tool, Map.of("siteId", 5, "nodeId", 7)).contains("An administrator can."));
  }

  /** A space the user can't see isn't named as the one whose managers can. */
  @Test
  void aSpaceTheUserCannotSeeIsNotNamed() {
    site = new PortalConfig(PortalConfig.PORTAL_TYPE, "sales-public");
    site.setLabel("Sales online");
    site.setEditPermission("manager:" + GROUP);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    when(aclService.canViewSite(SITE_KEY, USER)).thenReturn(true);
    when(spaceService.canViewSpace(any(), anyString())).thenReturn(false);
    assertEquals(notAllowed("change the menu of the site 'Sales online'", "An administrator"),
                 refusal("update_page", Map.of("nodeId", 7)));
  }

  /** What the user can't see and what doesn't exist get one answer, with no name. */
  @Test
  void whatCannotBeSeenAnswersAsWhatDoesNotExist() throws Exception {
    when(siteLayoutService.getSite(6L, USER)).thenThrow(new ObjectNotFoundException("no"));
    when(siteLayoutService.getSite(5L, USER)).thenThrow(new IllegalAccessException("hidden"));
    assertEquals(McpToolRights.NOT_FOUND, refusal("update_site", Map.of("siteId", 6)));
    assertEquals(McpToolRights.NOT_FOUND, refusal("update_site", Map.of("siteId", 5)));
    assertEquals(McpToolRights.NOT_FOUND, refusal("delete_page", Map.of("nodeId", 8)));
    assertEquals(McpToolRights.NOT_FOUND, refusal("delete_page", Map.of("nodeId", 7)));
    assertEquals(McpToolRights.NOT_FOUND, refusal("publish_layout", Map.of("pageRef", PAGE_REF)));
    Page page = page();
    assertEquals(McpToolRights.NOT_FOUND, refusal("publish_layout", Map.of("pageRef", PAGE_REF)));
    assertEquals("Home", page.getTitle());
  }

  /** A draft is reached through its live site only. */
  @Test
  void aDraftSiteIsNotFound() throws Exception {
    when(siteLayoutService.getSite(9L, USER)).thenReturn(new PortalConfig(PortalConfig.DRAFT, "draft"));
    assertEquals(McpToolRights.NOT_FOUND, refusal("update_site", Map.of("siteId", 9)));
  }

  /** A page's layout has the right of the page, not of its site. */
  @Test
  void publishingAPageReadsTheRightOnThePage() {
    page();
    when(aclService.canViewSite(any(), anyString())).thenReturn(true);
    when(aclService.canViewPage(any(), anyString())).thenReturn(true);
    assertTrue(refusal("publish_layout", Map.of("pageRef", PAGE_REF)).contains("publish the layout of the page 'Home'"));
    when(aclService.canEditPage(any(PageKey.class), anyString())).thenReturn(true);
    assertDoesNotThrow(() -> precheck.check("publish_layout", Map.of("pageRef", PAGE_REF), USER));
  }

  /** A page open to everyone in a site the user can't see has its title told to nobody. Mutant: the site not read. */
  @Test
  void aPageOfAHiddenSiteIsNotNamed() {
    page();
    when(aclService.canViewPage(any(), anyString())).thenReturn(true);
    when(aclService.canViewSite(any(), anyString())).thenReturn(false);
    assertEquals(McpToolRights.NOT_FOUND, refusal("publish_layout", Map.of("pageRef", PAGE_REF)));
  }

  /** What is missing or unreadable is for the tool to tell, not a question of rights. */
  @Test
  void aCallThatNamesNothingIsLeftToTheTool() {
    assertDoesNotThrow(() -> precheck.check("update_site", Map.of(), USER));
    assertDoesNotThrow(() -> precheck.check("update_site", Map.of("siteId", "abc"), USER));
    assertDoesNotThrow(() -> precheck.check("delete_page", Map.of(), USER));
    assertDoesNotThrow(() -> precheck.check("publish_layout", Map.of("pageRef", "not a reference"), USER));
  }

  private Page page() {
    Page page = new Page();
    page.setName("home");
    page.setTitle("Home");
    page.setEditPermission("manager:" + GROUP);
    when(layoutService.getPage(any(PageKey.class))).thenReturn(page);
    return page;
  }

  private static String notAllowed(String action, String whoCan) {
    return McpToolRights.notAllowed(action, whoCan).getMessage();
  }

  private String refusal(String tool, Map<String, Object> arguments) {
    return assertThrows(IllegalArgumentException.class, () -> precheck.check(tool, arguments, USER)).getMessage();
  }

}
