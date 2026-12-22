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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.social.hidden.service.HiddenApplicationService;
import io.meeds.social.search.model.SearchFieldSettings;
import io.meeds.social.search.plugin.SearchFieldHiddenApplicationPlugin;
import io.meeds.social.util.JsonUtils;

@Service
public class SearchFieldPortletInstancePreferencePlugin extends SettingNamePortletInstancePreferencePlugin {

  private static final String      SETTINGS_PREFERENCE = "settings";

  @Autowired
  private HiddenApplicationService hiddenApplicationService;

  @Override
  public String getPortletName() {
    return "SearchField";
  }

  @Override
  protected PortletInstancePreference toCopy(PortletInstancePreference preference, String sourceName, boolean copy) {
    if (!StringUtils.equals(SETTINGS_PREFERENCE, preference.getName())) {
      return preference;
    }
    SearchFieldSettings settings;
    boolean changed = false;
    try {
      settings = SearchFieldSettings.parse(preference.getValue());
    } catch (IllegalArgumentException e) {
      // As the source shows them: the default settings
      settings = SearchFieldSettings.parse(null);
      changed = true;
    }
    // A template or a page copy may be read by people outside the selected spaces; a duplicated section or site keeps them,
    // as People list keeps its groups (PO, 2026-12-22)
    if (!copy && !settings.getSpaceIds().isEmpty()) {
      settings.setSpaceIds(List.of());
      changed = true;
    }
    // The source keeps Allow hiding by its name, which a copy does not take: its settings carry it to the copy
    if (StringUtils.isNotBlank(sourceName)) {
      boolean allowed = hiddenApplicationService.isHideAllowed(SearchFieldHiddenApplicationPlugin.APPLICATION_TYPE, sourceName);
      if (settings.getAllowHiding() != allowed) {
        settings.setAllowHiding(allowed);
        changed = true;
      }
    }
    return changed ? new PortletInstancePreference(preference.getName(), JsonUtils.toJsonString(settings)) : preference;
  }

  @Override
  protected boolean isNameKeptInDraft() {
    return true;
  }

}
