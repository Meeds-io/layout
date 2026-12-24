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

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.exoplatform.services.security.Identity;

/**
 * The window an {@link io.meeds.layout.plugin.EmailRendererPlugin} renders,
 * and for whom
 *
 * @param preferences    the window's preferences, never null
 * @param locale         the email's language
 * @param baseUrl        the platform's address, with no trailing slash, that a
 *                         path of the platform is prefixed with
 * @param audienceAccess for whom a list of contents is shown
 * @param identity       the user every content is read as: one they may not
 *                         read gives no block
 * @param items          the titles the page's other blocks list, in the page's
 *                         order, for a renderer written from them; none for
 *                         any other
 * @param deadline       when a renderer that waits for an answer stops waiting
 */
public record EmailRenderContext(Map<String, String> preferences,
                                 Locale locale,
                                 String baseUrl,
                                 AudienceAccess audienceAccess,
                                 Identity identity,
                                 List<String> items,
                                 Instant deadline) {

  public EmailRenderContext {
    preferences = preferences == null ? Map.of() : preferences;
    items = items == null ? List.of() : List.copyOf(items);
  }

  public EmailRenderContext(Map<String, String> preferences,
                            Locale locale,
                            String baseUrl,
                            AudienceAccess audienceAccess,
                            Identity identity) {
    this(preferences, locale, baseUrl, audienceAccess, identity, null, null);
  }

}
