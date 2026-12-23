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
package io.meeds.layout.plugin;

import org.exoplatform.portal.mop.page.PageKey;

import io.meeds.layout.model.AudienceAccess;

/**
 * Says for whom a page is built, when its content must show a requester what
 * its recipients get rather than what the requester can open: a module whose
 * pages are sent, as a newsletter's are, answers for its own pages. Collected
 * as beans at the first lookup.
 */
public interface PageAudiencePlugin {

  /**
   * @param  pageKey  a page, or a draft of one
   * @param  username the requester
   * @return          for whom the page's content is shown to that requester,
   *                  null when the plugin does not answer for that page or
   *                  that requester
   */
  AudienceAccess getAudienceAccess(PageKey pageKey, String username);

}
