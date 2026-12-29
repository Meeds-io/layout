/*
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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.security.Identity;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.attachment.model.FileAttachmentObject;
import org.exoplatform.social.attachment.model.FileAttachmentResourceList;
import org.exoplatform.social.attachment.model.ObjectAttachmentOperationReport;
import org.exoplatform.social.core.manager.IdentityManager;
import org.exoplatform.upload.UploadResource;
import org.exoplatform.upload.UploadService;

import io.meeds.layout.model.AttachedImage;
import io.meeds.layout.model.ImageConsumption;
import io.meeds.layout.model.ImageTarget;
import io.meeds.layout.model.LayoutModel;

/**
 * The images a layout write consumes, as the editor's background inputs save
 * them: each upload id of the call is resolved while the description is
 * applied and before any write, then saved as an attachment of its background
 * keyed on the live page or site, as the user, through the attachment
 * service's edit check; the attachment URL replaces the placeholder in the
 * layout before the draft is written; the upload resources are released
 * whether the write succeeds or fails, and the attachments created are
 * deleted when the write that follows them fails.
 */
@Service
public class LayoutImageService {

  public static final String IMAGE_NOT_SAVED = "could not be saved: image";

  public static final String ATTACHMENT_URL  = "/portal/rest/v1/social/attachments/%s/%s/%s";

  /**
   * The image types upload_layout_image stages, the only ones a consuming
   * call takes: a resource another door staged with another type is refused
   */
  public static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

  private static final Log   LOG             = ExoLogger.getLogger(LayoutImageService.class);

  @Autowired
  private UploadService      uploadService;

  @Autowired
  private IdentityManager    identityManager;

  @Autowired
  private AttachmentService  attachmentService;

  @Autowired
  private UserACL            userAcl;

  /**
   * @param keyPrefix the live page's or site's storage id, page_&lt;id&gt; or
   *          site_&lt;id&gt;, the first segment of every attachment key the
   *          call creates
   * @param username the user consuming the ids
   * @return the consumption the call's writers claim their upload ids on: a
   *         staged resource the user may consume, owner-less or their own,
   *         and of an image type the upload tool stages
   */
  public ImageConsumption consumption(String keyPrefix, String username) {
    return new ImageConsumption(keyPrefix, id -> isConsumable(uploadService.getUploadResource(id), username));
  }

  /**
   * @param uploadId an upload id a call carries
   * @param username the user consuming it
   * @return whether a consuming call takes it: a staged resource, owner-less
   *         or the user's own, of an image type the upload tool stages
   */
  public boolean isConsumable(String uploadId, String username) {
    return isConsumable(uploadService.getUploadResource(uploadId), username);
  }

  /**
   * @param  maxSize the largest image accepted, in bytes
   * @return         whether the upload is an image the user staged, of that
   *                 size at most
   */
  public boolean isConsumable(String uploadId, String username, long maxSize) {
    UploadResource resource = uploadService.getUploadResource(uploadId);
    return isConsumable(resource, username) && resource.getUploadedSize() <= maxSize;
  }

  private static boolean isConsumable(UploadResource resource, String username) {
    return resource != null
           && (resource.getOwner() == null || resource.getOwner().equals(username))
           && resource.getMimeType() != null
           && IMAGE_TYPES.contains(resource.getMimeType());
  }

  /**
   * Saves each claimed image as an attachment of its target, as the user, and
   * records its URL on the consumption
   *
   * @param images the call's consumption
   * @param username the user writing the layout
   * @throws ObjectNotFoundException when a target no longer exists
   * @throws IllegalAccessException when the user may not edit a target
   */
  public void attach(ImageConsumption images, String username) throws ObjectNotFoundException, IllegalAccessException {
    if (images.isEmpty()) {
      return;
    }
    Identity identity = userAcl.getUserIdentity(username);
    for (Map.Entry<String, ImageTarget> entry : images.getTargets().entrySet()) {
      String uploadId = entry.getKey();
      ImageTarget target = entry.getValue();
      List<String> before = new ArrayList<>(attachmentService.getAttachmentFileIds(target.objectType(), target.objectId()));
      FileAttachmentResourceList list = new FileAttachmentResourceList();
      list.setObjectType(target.objectType());
      list.setObjectId(target.objectId());
      list.setUserIdentityId(Long.parseLong(identityManager.getOrCreateUserIdentity(username).getId()));
      list.setUploadedFiles(new ArrayList<>(List.of(new FileAttachmentObject(null, uploadId, null, null, null, null))));
      list.setAttachedFiles(before.stream().map(fileId -> new FileAttachmentObject(fileId, null, null, null, null, null)).toList());
      ObjectAttachmentOperationReport report;
      try {
        report = attachmentService.saveAttachments(list, identity);
      } catch (ObjectNotFoundException | IllegalAccessException e) {
        throw e;
      } catch (RuntimeException e) {
        LOG.debug("Image {} could not be attached to {} {}", uploadId, target.objectType(), target.objectId(), e);
        throw new IllegalStateException(IMAGE_NOT_SAVED);
      }
      if (report != null && report.getErrorByUploadId() != null && report.getErrorByUploadId().containsKey(uploadId)) {
        throw new IllegalStateException(IMAGE_NOT_SAVED);
      }
      List<String> created = new ArrayList<>(attachmentService.getAttachmentFileIds(target.objectType(), target.objectId()));
      created.removeAll(before);
      if (created.size() != 1) {
        throw new IllegalStateException(IMAGE_NOT_SAVED);
      }
      String fileId = created.get(0);
      images.addAttached(new AttachedImage(target.objectType(), target.objectId(), fileId));
      images.setUrl(uploadId, String.format(ATTACHMENT_URL, target.objectType(), target.objectId(), fileId));
    }
  }

  /**
   * Replaces every placeholder of the layout tree with the URL of the
   * attachment saved for it
   *
   * @param root the layout to write
   * @param images the call's consumption, its attachments saved
   */
  public void substitute(LayoutModel root, ImageConsumption images) {
    if (root == null) {
      return;
    }
    root.setBackgroundImage(images.resolve(root.getBackgroundImage()));
    root.setTextTitleBackgroundImage(images.resolve(root.getTextTitleBackgroundImage()));
    root.setTextHeaderBackgroundImage(images.resolve(root.getTextHeaderBackgroundImage()));
    if (root.getChildren() != null) {
      root.getChildren().forEach(child -> substitute(child, images));
    }
  }

  /**
   * Deletes the attachments the call created, when the layout write that
   * followed them failed
   *
   * @param images the call's consumption
   */
  public void compensate(ImageConsumption images) {
    for (AttachedImage image : images.getAttached()) {
      attachmentService.deleteAttachment(image.objectType(), image.objectId(), image.fileId());
    }
  }

  /**
   * Releases every upload resource the call claimed: a consumed one is
   * already gone, an unconsumed one goes with the failed call
   *
   * @param images the call's consumption
   */
  public void release(ImageConsumption images) {
    images.getTargets().keySet().forEach(uploadService::removeUploadResource);
  }

}
