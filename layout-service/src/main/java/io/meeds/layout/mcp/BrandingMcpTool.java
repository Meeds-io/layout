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
package io.meeds.layout.mcp;

import java.util.List;
import java.util.Map;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;

import io.meeds.layout.constant.ThemePart;
import io.meeds.layout.constant.ThemeVersion;
import io.meeds.layout.model.BrandingImagesDescription;
import io.meeds.layout.model.NavigationDisplayDescription;
import io.meeds.layout.model.SidebarDisplayOptions;
import io.meeds.layout.model.ThemeDescription;
import io.meeds.layout.model.ThemesDescription;
import io.meeds.layout.model.TopbarDisplayOptions;
import io.meeds.layout.service.NavigationDisplayService;
import io.meeds.layout.service.ThemeAdministrationService;
import io.meeds.mcp.server.plugin.McpToolPlugin;

/**
 * The tools of the Branding and Theme administration and of the navigation
 * settings: every public method is an MCP tool described in
 * ai-tool-definitions.json, acting as the current user. A write applies to
 * every user at once, as the page's Apply does, after the platform's own
 * approval step for a caller whose token carries it. A tool maps its
 * arguments and calls the Services, whose refusals carry the fixed texts the
 * agent reads: {@code does not exist: <object>}, {@code not allowed:
 * <reason>}, {@code value is not accepted for <argument>}, {@code could not
 * be saved: <object>}.
 */
@Service
@Profile("mcp-server")
public class BrandingMcpTool implements McpToolPlugin {

  @Autowired
  private ThemeAdministrationService themeAdministrationService;

  @Autowired
  private NavigationDisplayService   navigationDisplayService;

  /**
   * @return the themes, the Default Theme and the theme in use marked, and
   *         the display modes offered to users
   */
  public ThemesDescription listThemes() throws IllegalAccessException {
    return themeAdministrationService.getThemes(getCurrentUserName());
  }

  /**
   * @param  themeId a theme id, null for the theme in use
   * @return         the theme by area: the settings both versions share,
   *                 then the light and the dark version, with the Auto text
   *                 and icon colors and the Automatic dark values listed
   */
  public ThemeDescription getTheme(Long themeId) throws IllegalAccessException, ObjectNotFoundException {
    return themeAdministrationService.getTheme(themeId, getCurrentUserName());
  }

  /**
   * Adds a theme started from another one, and makes it the theme in use
   * when asked.
   *
   * @param  name             the new theme's name
   * @param  startFromThemeId the theme it starts from, null for the theme in
   *                            use
   * @param  setInUse         whether it becomes the theme in use
   * @return                  the new theme
   */
  public ThemeDescription createTheme(String name, Long startFromThemeId, Boolean setInUse) throws IllegalAccessException,
                                                                                         ObjectNotFoundException {
    return themeAdministrationService.createTheme(name, startFromThemeId, Boolean.TRUE.equals(setInUse), getCurrentUserName());
  }

  /**
   * Updates one area of a theme in its light version, its dark version or
   * both; it may also rename the theme and make it the theme in use. The
   * area is required when options are set or reset.
   *
   * @param  themeId  a theme id, null for the theme in use
   * @param  part     the area of the options
   * @param  version  light, dark or both, light when omitted
   * @param  options  the options to set
   * @param  reset    the options to set back to their default, as
   *                    {@link ThemeAdministrationService#updateTheme} says
   * @param  name     the new name
   * @param  setInUse whether it becomes the theme in use
   * @return          the theme as stored
   */
  public ThemeDescription updateTheme(Long themeId, // NOSONAR the tool's arguments
                                      String part,
                                      String version,
                                      Map<String, String> options,
                                      List<String> reset,
                                      String name,
                                      Boolean setInUse) throws IllegalAccessException, ObjectNotFoundException {
    ThemePart themePart = part == null && MapUtils.isEmpty(options) && CollectionUtils.isEmpty(reset) ? null : ThemePart.parse(part);
    return themeAdministrationService.updateTheme(themeId,
                                                  themePart,
                                                  ThemeVersion.parse(version),
                                                  options,
                                                  reset,
                                                  name,
                                                  Boolean.TRUE.equals(setInUse),
                                                  getCurrentUserName());
  }

  /**
   * Replaces or removes the logo and the favicon, light and dark, from
   * uploads.
   *
   * @param  logoUploadId        the upload of the light logo
   * @param  darkLogoUploadId    the upload of the dark logo
   * @param  faviconUploadId     the upload of the light favicon
   * @param  darkFaviconUploadId the upload of the dark favicon
   * @param  remove              the images to remove
   * @return                     what changed
   */
  public BrandingImagesDescription updateBranding(String logoUploadId,
                                                  String darkLogoUploadId,
                                                  String faviconUploadId,
                                                  String darkFaviconUploadId,
                                                  List<String> remove) throws IllegalAccessException, ObjectNotFoundException {
    return themeAdministrationService.updateBranding(logoUploadId,
                                                     darkLogoUploadId,
                                                     faviconUploadId,
                                                     darkFaviconUploadId,
                                                     remove,
                                                     getCurrentUserName());
  }

  /**
   * Updates what the topbar shows and how the sidebar may be displayed: a
   * field omitted keeps its value, the applications listed are merged by
   * identifier or by the name shown in the user's language, the allowed
   * modes replace the list. Applies at once to every user; not a draft.
   * Returns both parts as stored, each application named in the user's
   * language.
   */
  public NavigationDisplayDescription updateNavigationDisplay(TopbarDisplayOptions topbar,
                                                              SidebarDisplayOptions sidebar) throws ObjectNotFoundException,
                                                                                            IllegalAccessException {
    return navigationDisplayService.updateNavigationDisplay(topbar, sidebar, getCurrentUserName(), getCurrentUserLocale());
  }
}
