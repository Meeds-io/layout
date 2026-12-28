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

import java.util.List;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.services.security.Identity;

import io.meeds.layout.model.EmailBlock;
import io.meeds.layout.model.EmailRenderContext;
import io.meeds.layout.model.EmailRendererSettingContext;

/**
 * What the newsletter module asks of an application placed on a newsletter's
 * page. Each application contributes one, a non-final {@code @Service} of its
 * own add-on that layout collects through the bridge
 * ({@link io.meeds.layout.service.EmailRendererService}); the module reaches an
 * application's content only through it, and transfers each call to the
 * application's owning Service.
 */
public interface EmailRendererPlugin {

  /**
   * @return the application's content id, {@code <application>/<portlet>}
   */
  String getApplicationKey();

  /**
   * @return the CMS type a CMS-keyed application keys its settings by, unique
   *         among the renderers; null for an application that keys none,
   *         whose renderer implements none of the setting methods below and
   *         is never asked for them
   */
  default String getSettingType() {
    return null;
  }

  /**
   * @return whether the application can be called now: the module calls
   *         nothing else of a renderer that is not ready
   */
  default boolean isReady() {
    return true;
  }

  /**
   * @return whether the window is written from what the page's other blocks
   *         list: it is then rendered after them, with their titles in its
   *         context
   */
  default boolean isWrittenFromItems() {
    return false;
  }

  /**
   * Renders a window for an email, its content read as the context's user
   *
   * @param  context   the window, the user it is read as and the audience
   * @return           the block, null when the window shows nothing: no
   *                   content, or none the user may read. A window that lists
   *                   the contents of a period and lists none this time
   *                   answers {@link EmailBlock#noNewContent} instead, which
   *                   shows nothing either and says why. None by default: an
   *                   application that renders none is left out of the email.
   * @throws Exception when the content can't be read, which fails the
   *                   composition rather than send an email without it
   */
  default EmailBlock render(EmailRenderContext context) throws Exception { // NOSONAR each application reads its own storage
    return null;
  }

  /**
   * A CMS-keyed application's
   *
   * @param  settingName a setting name a window carries
   * @return             the page reference the setting is recorded under,
   *                     null when no setting has that name
   */
  default String getSettingPageReference(String settingName) {
    throw new UnsupportedOperationException(String.format("%s keys no setting", getApplicationKey()));
  }

  /**
   * A CMS-keyed application's
   *
   * @param  pageReference a page reference
   * @return               the names of the settings recorded under it, a
   *                       window still naming them or not: the newsletter
   *                       module reads them to delete the content of a draft
   *                       whose window is gone. None by default: an
   *                       application that cannot list them leaves such
   *                       content behind.
   */
  default List<String> getSettingNames(String pageReference) {
    return List.of();
  }

  /**
   * A CMS-keyed application's: creates a window's first setting, named the
   * context's setting name, as the application's portlet does at its first
   * render, the window's import preferences imported into it, recorded under
   * the context's page reference
   *
   * @param  context                 the window, the new name and the acting
   *                                   user
   * @return                         the created setting's name
   * @throws IllegalAccessException  when the owning Service refuses the user
   * @throws ObjectNotFoundException when an object the import names is gone
   */
  default String createSetting(EmailRendererSettingContext context) throws IllegalAccessException, ObjectNotFoundException {
    throw new UnsupportedOperationException(String.format("%s keys no setting", getApplicationKey()));
  }

  /**
   * A CMS-keyed application's: copies a setting and its content onto a new
   * setting, named the context's setting name, recorded under the context's
   * page reference
   *
   * @param  sourceSettingName       the setting to copy
   * @param  context                 the window the copy is for, the new name
   *                                   and the acting user
   * @return                         the copy's name
   * @throws IllegalAccessException  when the user may not read the source
   * @throws ObjectNotFoundException when the source does not exist
   */
  default String copySetting(String sourceSettingName,
                             EmailRendererSettingContext context) throws IllegalAccessException, ObjectNotFoundException {
    throw new UnsupportedOperationException(String.format("%s keys no setting", getApplicationKey()));
  }

  /**
   * A CMS-keyed application's: deletes a setting with all the content it
   * holds, transferred to the application's owning Service, which checks that
   * the user may edit the setting and deletes the setting last
   *
   * @param  settingName             the setting to delete
   * @param  identity                the acting user
   * @throws IllegalAccessException  when the user may not edit the setting
   * @throws ObjectNotFoundException when no setting has that name
   */
  default void deleteSetting(String settingName, Identity identity) throws IllegalAccessException, ObjectNotFoundException {
    throw new UnsupportedOperationException(String.format("%s keys no setting", getApplicationKey()));
  }

}
