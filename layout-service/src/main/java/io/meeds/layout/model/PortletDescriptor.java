/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2024 Meeds Association contact@meeds.io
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
package io.meeds.layout.model;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PortletDescriptor {

  private String       name;

  private String       description;

  private String       applicationName;

  private String       portletName;

  private List<String> supportedModes;

  /**
   * The modes the Portlets administration and the site layout editor offer on
   * an instance of the portlet: its supported modes, but the EDIT one when the
   * portlet withholds it from its instances. The page editor keeps reading the
   * supported modes.
   */
  private List<String> instanceSupportedModes;

  private boolean      editable;

  /**
   * The preference names only the portlet itself writes, declared by its
   * {@code layout-protected-preferences} init-param: the layout API neither
   * stores nor returns them on a client's behalf.
   */
  private List<String> protectedPreferences;

  /**
   * The preference names only an administrator writes, declared by its
   * {@code layout-administrator-preferences} init-param: the layout API keeps
   * another user's value only when a section template or a portlet instance
   * holds it.
   */
  private List<String> administratorPreferences;

  public String getContentId() {
    return applicationName + "/" + portletName;
  }

}
