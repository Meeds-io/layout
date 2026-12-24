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
package io.meeds.layout.util;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.portal.pom.spi.portlet.Preference;

import io.meeds.layout.model.PortletInstancePreference;

public class PortletUtils {

  private PortletUtils() {
    // Utility class
  }

  /**
   * @param contentId a window's content id, or a portlet name
   * @return the name of the portlet, the last part of the content id; null when
   *         there is none
   */
  public static String getPortletName(String contentId) {
    if (contentId == null) {
      return null;
    }
    String portletName = contentId.substring(contentId.lastIndexOf('/') + 1).trim();
    return portletName.isEmpty() ? null : portletName;
  }

  /**
   * The preferences to save on an existing window from posted ones: the posted
   * values replace the window's preferences, or are set over them when
   * keepExisting is true. A protected preference is written by its portlet
   * only: a posted one is refused, a stored one is kept. A reserved preference,
   * one that only an administrator writes and that the user may not change,
   * accepts its stored value or null alone, and keeps its stored value when the
   * posted values replace the whole set, unless they send null.
   *
   * @param preferences the posted preferences
   * @param protectedNames the protected preference names
   * @param reservedNames the reserved preference names
   * @param storedPreferences reads the window's stored preferences, called only
   *          when they are needed
   * @param keepExisting whether the posted values are set over the stored ones
   * @param applicationId the window, named by a refusal
   * @param username the user, named by a refusal
   * @return the preferences to save
   * @throws IllegalAccessException when a posted preference is refused
   */
  public static Portlet getPreferencesToSave(List<PortletInstancePreference> preferences,
                                             Set<String> protectedNames,
                                             Set<String> reservedNames,
                                             Supplier<Portlet> storedPreferences,
                                             boolean keepExisting,
                                             long applicationId,
                                             String username) throws IllegalAccessException {
    if (preferences.stream().anyMatch(preference -> protectedNames.contains(preference.getName()))) {
      throw new IllegalAccessException(String.format("A protected preference of application %s can't be set by user %s",
                                                     applicationId,
                                                     username));
    }
    Portlet stored = keepExisting || !protectedNames.isEmpty() || !reservedNames.isEmpty() ? storedPreferences.get() : null;
    if (preferences.stream()
                   .anyMatch(preference -> reservedNames.contains(preference.getName()) && changesValue(preference, stored))) {
      throw new IllegalAccessException(String.format("An administrator preference of application %s can't be set by user %s",
                                                     applicationId,
                                                     username));
    }
    Portlet result;
    if (keepExisting) {
      result = stored == null ? new Portlet() : stored;
    } else {
      result = new Portlet();
      if (stored != null) {
        Stream.concat(protectedNames.stream(), reservedNames.stream())
              .map(stored::getPreference)
              .filter(Objects::nonNull)
              .forEach(result::putPreference);
      }
    }
    preferences.forEach(preference -> result.setValue(preference.getName(), preference.getValue()));
    return result;
  }

  private static boolean changesValue(PortletInstancePreference preference, Portlet storedPreferences) {
    if (preference.getValue() == null) {
      return false;
    }
    Preference stored = storedPreferences == null ? null : storedPreferences.getPreference(preference.getName());
    return stored == null || !preference.getValue().equals(stored.getValue());
  }

}
