/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.plugin.renderer;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.pom.spi.portlet.Portlet;

import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.social.search.model.SearchFieldSettings;
import io.meeds.social.util.JsonUtils;

@Service
public class SearchFieldPortletInstancePreferencePlugin extends SettingNamePortletInstancePreferencePlugin {

  private static final String SETTINGS_PREFERENCE = "settings";

  @Override
  public String getPortletName() {
    return "SearchField";
  }

  @Override
  public List<PortletInstancePreference> generatePreferences(Application application,
                                                             Portlet preferences,
                                                             PortletInstanceContext portletInstanceContext) {
    List<PortletInstancePreference> generated = super.generatePreferences(application, preferences, portletInstanceContext);
    if (isDraft(portletInstanceContext)) {
      return generated;
    }
    // A copy, a template or a clone may be read by people outside the selected spaces, and cannot be told apart
    return generated.stream()
                    .map(p -> StringUtils.equals(SETTINGS_PREFERENCE, p.getName()) ? new PortletInstancePreference(p.getName(),
                                                                                                                   withoutSpaces(p.getValue())) :
                                                                                   p)
                    .toList();
  }

  @Override
  protected boolean isNameKeptInDraft() {
    return true;
  }

  private String withoutSpaces(String json) {
    SearchFieldSettings settings;
    try {
      settings = SearchFieldSettings.parse(json);
    } catch (IllegalArgumentException e) {
      return "{}";
    }
    if (settings.getSpaceIds().isEmpty()) {
      return json;
    }
    settings.setSpaceIds(List.of());
    return JsonUtils.toJsonString(settings);
  }

}
