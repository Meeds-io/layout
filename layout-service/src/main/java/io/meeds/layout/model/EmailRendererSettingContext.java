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
package io.meeds.layout.model;

import java.util.Map;

import org.exoplatform.services.security.Identity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The window an {@link io.meeds.layout.plugin.EmailRendererPlugin} creates or
 * copies a setting for, and who acts
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailRendererSettingContext {

  /**
   * The new setting's name, chosen by the newsletter module in CMSPortlet's
   * shape: Untitled-{window storage id}-{UUID}
   */
  private String              settingName;

  /** The window's preferences, its import preferences included */
  private Map<String, String> preferences;

  /** The page reference the new setting is recorded under */
  private String              pageReference;

  /** The space the page belongs to, 0 for none */
  private long                spaceId;

  /** The acting user */
  private Identity            identity;

  /** The acting user's social identity id, recorded as the setting's creator */
  private long                identityId;

}
