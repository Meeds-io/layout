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

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.social.hidden.service.HiddenApplicationService;
import io.meeds.social.util.JsonUtils;
import io.meeds.social.welcome.model.WelcomeMessageSettings;
import io.meeds.social.welcome.plugin.WelcomeMessageHiddenApplicationPlugin;

@Service
public class WelcomeMessagePortletInstancePreferencePlugin extends SettingNamePortletInstancePreferencePlugin {

  private static final String      SETTINGS_PREFERENCE = "settings";

  @Autowired
  private HiddenApplicationService hiddenApplicationService;

  @Override
  public String getPortletName() {
    return "WelcomeMessage";
  }

  @Override
  protected PortletInstancePreference toCopy(PortletInstancePreference preference, String sourceName) {
    if (StringUtils.isBlank(sourceName) || !StringUtils.equals(SETTINGS_PREFERENCE, preference.getName())) {
      return preference;
    }
    WelcomeMessageSettings settings;
    boolean readable = true;
    try {
      settings = WelcomeMessageSettings.parse(preference.getValue());
    } catch (IllegalArgumentException e) {
      // As the source shows them: the default settings
      settings = WelcomeMessageSettings.parse(null);
      readable = false;
    }
    // The source keeps Allow hiding by its name, which a copy does not take: its settings carry it to the copy
    boolean allowed = hiddenApplicationService.isHideAllowed(WelcomeMessageHiddenApplicationPlugin.APPLICATION_TYPE, sourceName);
    if (readable && settings.getAllowHiding() == allowed) {
      return preference;
    }
    settings.setAllowHiding(allowed);
    return new PortletInstancePreference(preference.getName(), JsonUtils.toJsonString(settings));
  }

  @Override
  protected boolean isNameKeptInDraft() {
    return true;
  }

}
