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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;

import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.model.PortletInstancePreference;

/**
 * Writes the preferences of a top bar navigation and the images of its cards
 * together: a card is never saved without its image, nor the reverse.
 */
@Service
public class TopBarMenuPreferencesWriter {

  @Autowired
  private LayoutService              layoutService;

  @Autowired
  private SiteLayoutService          siteLayoutService;

  @Autowired
  private TopBarMenuCardImageService cardImageService;

  /**
   * @param  site                    the site holding the menu
   * @param  window                  the menu's window in the site's layout
   * @param  preferences             the preferences to set, already checked
   * @param  images                  upload id by page name, blank to remove
   *                                   the card's image, already checked
   * @param  username                the acting user
   * @throws ObjectNotFoundException when the site or the window is gone
   * @throws IllegalAccessException  when the user may not edit the site
   */
  public void write(PortalConfig site,
                    Application window,
                    List<PortletInstancePreference> preferences,
                    Map<String, String> images,
                    String username) throws ObjectNotFoundException, IllegalAccessException {
    Portlet stored = layoutService.load(window.getState());
    String menuName = stored == null ? null : stored.getValue(TopBarMenuPreferences.MENU_NAME);
    List<PortletInstancePreference> values = new ArrayList<>(preferences);
    if (StringUtils.isBlank(menuName)) {
      menuName = UUID.randomUUID().toString().replace("-", "");
      values.add(new PortletInstancePreference(TopBarMenuPreferences.MENU_NAME, menuName));
    }
    cardImageService.saveImages(site.getId(), menuName, images, username, () -> {
      siteLayoutService.updateSiteApplicationPreferences(site.getSiteKey(),
                                                         Long.parseLong(window.getStorageId()),
                                                         values,
                                                         username,
                                                         true);
      return null;
    });
  }

}
