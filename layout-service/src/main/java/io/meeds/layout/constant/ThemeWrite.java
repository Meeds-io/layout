/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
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
package io.meeds.layout.constant;

/**
 * What a theme or branding publication writes: whether it is published once
 * more when it meets a state changed since it was built, and what its
 * failures are answered.
 */
public enum ThemeWrite {
  /** A theme write. */
  THEME(true, "could not be saved: theme", "could not be saved: the themes changed meanwhile, read them again"),
  /** A branding write that only removes images. */
  BRANDING(true, "could not be saved: branding", "could not be saved: the branding changed meanwhile, try again"),
  /**
   * A branding write with uploads, which the theme service removes on a
   * conflict.
   */
  BRANDING_UPLOADS(false,
                   "could not be saved: branding",
                   "could not be saved: the branding changed meanwhile, upload the images again");

  private final boolean retried;

  private final String  notSaved;

  private final String  changed;

  ThemeWrite(boolean retried, String notSaved, String changed) {
    this.retried = retried;
    this.notSaved = notSaved;
    this.changed = changed;
  }

  /**
   * @return whether a publication that meets a changed state is built and
   *         published once more
   */
  public boolean isRetried() {
    return retried;
  }

  /** @return the answer to a publication that could not be saved */
  public String getNotSaved() {
    return notSaved;
  }

  /** @return the answer to a publication that met a changed state */
  public String getChanged() {
    return changed;
  }
}
