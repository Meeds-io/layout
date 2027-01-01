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

import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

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
import io.meeds.mcp.server.plugin.McpToolCallPrecheck;
import io.meeds.mcp.server.util.McpToolRights;

/**
 * Refuses a change of a site, of its menu or of a layout before its user is
 * asked to approve it, when they have no right to make it (EXO-98516): the
 * assistant says so at once, and who can, instead of showing a card that
 * nothing could honour. It reads and changes nothing, refuses nothing
 * {@link LayoutMcpTool} would let run, and replaces none of its checks: the
 * tool reads the rights again when the call runs. What the user can't see gets
 * the same answer as what doesn't exist.
 */
@Service(LayoutRightsPrecheck.BEAN_NAME)
@Profile("mcp-server")
public class LayoutRightsPrecheck implements McpToolCallPrecheck {

  /** The bean's name, unique across the add-ons' prechecks. */
  public static final String       BEAN_NAME       = "layoutRightsPrecheck";

  private static final String      CREATE_SITE     = "create_site";

  private static final String      CREATE_PAGE     = "create_page";

  private static final String      PUBLISH_LAYOUT  = "publish_layout";

  private static final Set<String> SITE_TOOLS      = Set.of("update_site", "delete_site");

  private static final Set<String> MENU_ITEM_TOOLS = Set.of("update_page", "delete_page");

  private static final String      SPACE_GROUPS    = "/spaces/";

  private static final String      MANAGER         = "manager";

  private final LayoutAclService   aclService;

  private final SiteLayoutService  siteLayoutService;

  private final LayoutService      layoutService;

  private final NavigationService  navigationService;

  private final SpaceService       spaceService;

  /**
   * @param aclService the rights on sites, menus and pages
   * @param siteLayoutService reads a site its user can see
   * @param layoutService reads the stored sites and pages
   * @param navigationService reads the stored menu items
   * @param spaceService names the space a site belongs to
   */
  @Autowired
  public LayoutRightsPrecheck(LayoutAclService aclService,
                              SiteLayoutService siteLayoutService,
                              LayoutService layoutService,
                              NavigationService navigationService,
                              SpaceService spaceService) {
    this.aclService = aclService;
    this.siteLayoutService = siteLayoutService;
    this.layoutService = layoutService;
    this.navigationService = navigationService;
    this.spaceService = spaceService;
  }

  /**
   * @param toolName the MCP tool name
   * @return true for the tools that create, change, delete or publish a site,
   *         a menu item or a layout
   */
  @Override
  public boolean supports(String toolName) {
    return CREATE_SITE.equals(toolName) || CREATE_PAGE.equals(toolName) || PUBLISH_LAYOUT.equals(toolName)
           || toolName != null && (SITE_TOOLS.contains(toolName) || MENU_ITEM_TOOLS.contains(toolName));
  }

  /**
   * @param toolName the MCP tool name
   * @return true for every tool this precheck supports
   */
  @Override
  public boolean checksRights(String toolName) {
    return supports(toolName);
  }

  /**
   * Checks the rights on what the call names. A call that names nothing is let
   * through: the tool tells what is missing.
   *
   * @param toolName the MCP tool name
   * @param arguments the call arguments, camel-case keys
   * @param username the user the call runs as
   * @throws IllegalArgumentException with a text written for the assistant when
   *           the user has no right, or can't see what the call names
   */
  @Override
  public void check(String toolName, Map<String, Object> arguments, String username) {
    if (CREATE_SITE.equals(toolName)) {
      if (!aclService.canAddSite(username)) {
        throw McpToolRights.notAllowed("create a site", McpToolRights.ADMINISTRATOR);
      }
    } else if (MENU_ITEM_TOOLS.contains(toolName)) {
      checkMenuItem(McpToolRights.id(arguments, "nodeId"), username);
    } else if (PUBLISH_LAYOUT.equals(toolName) && arguments.get("pageRef") != null) {
      checkPage(String.valueOf(arguments.get("pageRef")), username);
    } else {
      checkSite(McpToolRights.id(arguments, "siteId"), username, CREATE_PAGE.equals(toolName));
    }
  }

  /**
   * @param siteId the site's id, null when the call names none
   * @param username the user
   * @param menu whether the call changes the site's menu, else the site
   */
  private void checkSite(Long siteId, String username, boolean menu) {
    if (siteId == null) {
      return;
    }
    PortalConfig site;
    try {
      site = siteLayoutService.getSite(siteId, username);
    } catch (ObjectNotFoundException | IllegalAccessException e) {
      throw McpToolRights.notFound();
    }
    if (site == null || StringUtils.equalsIgnoreCase(site.getType(), PortalConfig.DRAFT)) {
      throw McpToolRights.notFound();
    }
    boolean allowed = menu ? aclService.canEditNavigation(site.getSiteKey(), username)
                           : aclService.canEditSite(site.getSiteKey(), username);
    if (!allowed) {
      throw siteRefusal(site, menu, username);
    }
  }

  /**
   * @param nodeId the menu item's id, null when the call names none
   * @param username the user
   */
  private void checkMenuItem(Long nodeId, String username) {
    if (nodeId == null) {
      return;
    }
    NodeData node = navigationService.getNodeById(nodeId);
    if (node == null) {
      throw McpToolRights.notFound();
    }
    SiteKey siteKey = node.getSiteKey();
    if (aclService.canEditNavigation(siteKey, username)) {
      return;
    }
    PortalConfig site = aclService.canViewSite(siteKey, username) ? layoutService.getPortalConfig(siteKey) : null;
    if (site == null) {
      throw McpToolRights.notFound();
    }
    throw siteRefusal(site, true, username);
  }

  /**
   * @param pageRef the reference of the page, as the call gives it
   * @param username the user
   */
  private void checkPage(String pageRef, String username) {
    PageKey pageKey;
    try {
      pageKey = PageKey.parse(pageRef.trim());
    } catch (RuntimeException e) {
      // the tool tells how a page is named
      return;
    }
    Page page = pageKey == null ? null : layoutService.getPage(pageKey);
    if (page == null) {
      throw McpToolRights.notFound();
    } else if (!aclService.canEditPage(pageKey, username)) {
      // a title is told only to who reads it with the tools: a page is seen in its site
      if (!aclService.canViewPage(pageKey, username) || !aclService.canViewSite(pageKey.getSite(), username)) {
        throw McpToolRights.notFound();
      }
      throw McpToolRights.notAllowed("publish the layout of the page '%s'".formatted(StringUtils.defaultIfBlank(page.getTitle(), page.getName())),
                    whoCan(page.getEditPermission(), username));
    }
  }

  /**
   * @param site a site the user sees
   * @param menu whether the call changes its menu, else the site
   * @param username the user
   * @return the refusal naming the space or the site, and who can
   */
  private IllegalArgumentException siteRefusal(PortalConfig site, boolean menu, String username) {
    Space space = PortalConfig.GROUP_TYPE.equalsIgnoreCase(site.getType()) ? spaceService.getSpaceByGroupId(site.getName()) : null;
    String named = space == null ? "site '%s'".formatted(StringUtils.defaultIfBlank(site.getLabel(), site.getName()))
                                 : "space '%s'".formatted(space.getDisplayName());
    return McpToolRights.notAllowed((menu ? "change the menu of the " : "change or delete the ") + named, whoCan(site.getEditPermission(), username));
  }

  /**
   * Names a role, never a person: who can edit is read off the permission of
   * the site or of the page. An administrator always can, and is the only one
   * named for a space the user can't see.
   *
   * @param editPermission the permission, as {@code membership:/group}
   * @param username the user who is told
   * @return who can, to start a sentence
   */
  private String whoCan(String editPermission, String username) {
    String membership = StringUtils.substringBefore(editPermission, ":");
    String groupId = StringUtils.substringAfter(editPermission, ":");
    if (MANAGER.equals(membership) && StringUtils.startsWith(groupId, SPACE_GROUPS)) {
      Space space = spaceService.getSpaceByGroupId(groupId);
      if (space != null && spaceService.canViewSpace(space, username)) {
        return "A manager of the space '%s', or an administrator,".formatted(space.getDisplayName());
      }
    }
    return McpToolRights.ADMINISTRATOR;
  }

}
