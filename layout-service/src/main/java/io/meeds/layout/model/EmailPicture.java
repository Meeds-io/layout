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

/**
 * A picture of the platform a block shows, which the newsletter module copies
 * so that the email loads it without a session
 *
 * @param reference the {@code src} the block's HTML carries for this picture,
 *                    replaced by the copy's address; an {@code img} whose
 *                    {@code src} is neither a reference nor an external
 *                    address is replaced by its {@code alt} text
 * @param mimeType  the picture's stored type
 * @param source    its bytes
 */
public record EmailPicture(String reference, String mimeType, EmailPictureSource source) {
}
