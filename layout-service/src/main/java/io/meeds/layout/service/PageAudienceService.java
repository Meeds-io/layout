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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Service;

import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.layout.model.AudienceAccess;
import io.meeds.layout.plugin.PageAudiencePlugin;

/**
 * For whom a page's content is shown to a requester, as the modules whose
 * pages are sent answer it ({@link PageAudiencePlugin}), asked in the order
 * of their beans. Each plugin is read at the first lookup that finds it. A
 * plugin that cannot be read, or fails, could have answered for the page:
 * the answer is then what all users open, never the requester's own view,
 * which on a sent page may open far more than its recipients get.
 */
@Service
public class PageAudienceService implements ApplicationContextAware {

  /**
   * The answer while a plugin fails or cannot be read: every user recipient
   * inside no space, only what is open to all users shown; a caller that
   * keeps what it computes tells it apart with {@link #isFailed}
   */
  public static final AudienceAccess            FAILED_ANSWER  = AudienceAccess.everyUserRecipient(spaceId -> false);

  private static final Log                      LOG            = ExoLogger.getLogger(PageAudienceService.class);

  private final Map<String, PageAudiencePlugin> plugins        = new ConcurrentHashMap<>();

  private ApplicationContext                    applicationContext;

  /**
   * @param  pageKey  a page, or a draft of one
   * @param  username the requester
   * @return          the first answer of a plugin, null when none answers:
   *                  the requester's own access then decides;
   *                  {@link #FAILED_ANSWER} when a plugin cannot be read or
   *                  fails before one answered
   */
  public AudienceAccess getAudienceAccess(PageKey pageKey, String username) {
    if (pageKey == null) {
      return null;
    }
    for (String beanName : applicationContext.getBeanNamesForType(PageAudiencePlugin.class)) {
      PageAudiencePlugin plugin = getPlugin(beanName);
      if (plugin == null) {
        return FAILED_ANSWER;
      }
      try {
        AudienceAccess access = plugin.getAudienceAccess(pageKey, username);
        if (access != null) {
          return access;
        }
      } catch (RuntimeException e) {
        LOG.warn("Page audience plugin {} failed to answer for page {}: only what all users open is shown",
                 beanName,
                 pageKey.format(),
                 e);
        return FAILED_ANSWER;
      }
    }
    return null;
  }

  /**
   * @param  access an answer of {@link #getAudienceAccess}
   * @return        whether it is the answer given while a plugin fails or
   *                cannot be read, not a plugin's own
   */
  public static boolean isFailed(AudienceAccess access) {
    return access == FAILED_ANSWER;
  }

  @Override
  public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
    this.applicationContext = applicationContext;
  }

  private PageAudiencePlugin getPlugin(String beanName) {
    PageAudiencePlugin plugin = plugins.get(beanName);
    if (plugin == null) {
      try {
        plugin = applicationContext.getBean(beanName, PageAudiencePlugin.class);
        plugins.put(beanName, plugin);
      } catch (RuntimeException e) {
        LOG.error("Page audience plugin {} could not be read: only what all users open is shown until the next lookup", beanName, e);
      }
    }
    return plugin;
  }

}
