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

import java.util.Collections;
import java.util.List;
import java.util.stream.StreamSupport;

import org.apache.commons.lang3.StringUtils;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.portal.pom.spi.portlet.Preference;

import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.plugin.PortletInstancePreferencePlugin;

/**
 * Copies every preference but the generated setting name: two instances sharing
 * it would also share the page that decides who can edit them
 */
public abstract class SettingNamePortletInstancePreferencePlugin implements PortletInstancePreferencePlugin {

  private static final String SETTING_PREFERENCE_NAME = "name";

  @Override
  public List<PortletInstancePreference> generatePreferences(Application application,
                                                             Portlet preferences,
                                                             PortletInstanceContext portletInstanceContext) {
    if (preferences == null) {
      return Collections.emptyList();
    }
    boolean draft = isDraft(portletInstanceContext);
    boolean copy = isCopy(portletInstanceContext);
    boolean keepName = isNameKeptInDraft() && draft;
    String sourceName = StreamSupport.stream(preferences.spliterator(), false)
                                     .filter(p -> StringUtils.equals(SETTING_PREFERENCE_NAME, p.getName()))
                                     .map(Preference::getValue)
                                     .findFirst()
                                     .orElse(null);
    return StreamSupport.stream(preferences.spliterator(), false)
                        .filter(p -> keepName || !StringUtils.equals(SETTING_PREFERENCE_NAME, p.getName()))
                        .map(p -> new PortletInstancePreference(p.getName(), p.getValue()))
                        .map(p -> draft ? p : toCopy(p, sourceName, copy))
                        .toList();
  }

  /**
   * @param  preference a preference of the source window
   * @param  sourceName the source's setting name, null when it has none
   * @return            the preference as a copy, a template or a clone takes it
   */
  protected PortletInstancePreference toCopy(PortletInstancePreference preference, String sourceName) {
    return preference;
  }

  /**
   * @param  preference a preference of the source window
   * @param  sourceName the source's setting name, null when it has none
   * @param  copy       whether it is a copy of a duplicated section or site,
   *                      which a template is not
   * @return            the preference as the copy, the template or the clone
   *                    takes it
   */
  protected PortletInstancePreference toCopy(PortletInstancePreference preference, String sourceName, boolean copy) {
    return toCopy(preference, sourceName);
  }

  /**
   * @return whether a draft, which is published back over the same window,
   *         keeps the name, and with it what users recorded on the window
   */
  protected boolean isNameKeptInDraft() {
    return false;
  }

  protected boolean isDraft(PortletInstanceContext context) {
    return context != null && context.getProperties() != null
        && Boolean.parseBoolean(context.getProperties().get(PortletInstanceContext.DRAFT_PROPERTY));
  }

  protected boolean isCopy(PortletInstanceContext context) {
    return context != null && context.getProperties() != null
        && Boolean.parseBoolean(context.getProperties().get(PortletInstanceContext.COPY_PROPERTY));
  }

}
