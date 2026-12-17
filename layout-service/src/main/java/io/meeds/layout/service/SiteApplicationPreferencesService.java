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
import java.util.function.Consumer;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.service.LayoutService;

import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.util.TopBarMenuPreferencesValidator;

/**
 * Writes the preferences of an application placed in a site layout, from
 * that application's settings drawer in the site layout editor. Only the
 * applications whose preferences have a validator here are configurable
 * this way: the site writer stores any value it is given.
 */
@Service
public class SiteApplicationPreferencesService {

  public static final String                                      NOT_CONFIGURABLE = "layout.siteApplication.notConfigurable";

  private static final Map<String, Consumer<Map<String, String>>> VALIDATORS       =
                                                                             Map.of(TopBarMenuPreferences.PORTLET_NAME,
                                                                                    TopBarMenuPreferencesValidator::validate);

  @Autowired
  private LayoutService                                           layoutService;

  @Autowired
  private LayoutAclService                                        aclService;

  @Autowired
  private SiteLayoutService                                       siteLayoutService;

  @Autowired
  private ApplicationSettingsService                              applicationSettingsService;

  /**
   * Sets the given preferences of a window of the site's layout, every other
   * preference of the window kept, a null value removing the stored one
   *
   * @param  siteKey                  the site, the user's draft when edited
   *                                    in the site layout editor
   * @param  applicationId            the window's storage id
   * @param  preferences              the preferences to set
   * @param  username                 the acting user
   * @throws ObjectNotFoundException  when the site or the window in its
   *                                    layout does not exist
   * @throws IllegalAccessException   when the user may not edit the site
   * @throws IllegalArgumentException when the application is not
   *                                    configurable this way, or a
   *                                    preference is refused, with its
   *                                    message code
   */
  public void updatePreferences(SiteKey siteKey,
                                long applicationId,
                                Map<String, String> preferences,
                                String username) throws ObjectNotFoundException, IllegalAccessException {
    PortalConfig portalConfig = layoutService.getPortalConfig(siteKey);
    if (portalConfig == null) {
      throw new ObjectNotFoundException(String.format("Site %s doesn't exist", siteKey));
    } else if (!aclService.canEditSite(portalConfig, username)) {
      throw new IllegalAccessException(String.format("User %s may not edit site %s", username, siteKey));
    }
    Application window = findApplication(portalConfig.getPortalLayout(), String.valueOf(applicationId));
    if (window == null) {
      throw new ObjectNotFoundException(String.format("Application with id %s wasn't found in site %s", applicationId, siteKey));
    }
    String portletName = StringUtils.substringAfter(StringUtils.defaultString(layoutService.getId(window.getState())), "/");
    Consumer<Map<String, String>> validator = VALIDATORS.get(portletName);
    if (validator == null) {
      throw new IllegalArgumentException(NOT_CONFIGURABLE);
    }
    validator.accept(preferences);
    List<PortletInstancePreference> values = new ArrayList<>();
    preferences.forEach((name, value) -> values.add(new PortletInstancePreference(name, value)));
    applicationSettingsService.runLocked(String.valueOf(siteKey), applicationId, () -> {
      siteLayoutService.updateSiteApplicationPreferences(siteKey, applicationId, values, username, true);
      return null;
    });
  }

  private Application findApplication(ModelObject modelObject, String storageId) {
    if (modelObject instanceof Application application) {
      return StringUtils.equals(application.getStorageId(), storageId) ? application : null;
    } else if (modelObject instanceof Container container && container.getChildren() != null) {
      for (ModelObject child : container.getChildren()) {
        Application application = findApplication(child, storageId);
        if (application != null) {
          return application;
        }
      }
    }
    return null;
  }

}
