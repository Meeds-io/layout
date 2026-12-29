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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.commons.file.model.FileItem;
import org.exoplatform.commons.file.services.FileService;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.security.Identity;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.attachment.model.FileAttachmentObject;
import org.exoplatform.social.attachment.model.FileAttachmentResourceList;
import org.exoplatform.social.core.manager.IdentityManager;
import org.exoplatform.social.metadata.MetadataService;
import org.exoplatform.social.metadata.model.MetadataItem;

import io.meeds.layout.model.LayoutWrite;

/**
 * The images of the cards shown in the submenus of a site's top bar
 * navigation: one attachment at most per card, its object being the site, the
 * menu and the page whose submenu shows the card. A draft site has images of
 * its own, copied from its live site and copied back at publication.
 * <p>
 * A file can't be brought back once deleted, and saving one ends the database
 * transaction it is saved in. So a write adds the new images beside those they
 * replace, and deletes the replaced ones once all is written, or the new ones
 * when it fails: whichever way it ends, a card has its former image or its new
 * one.
 */
@Service
public class TopBarMenuCardImageService {

  /** The object type of the attachments, whose plugin is Social's */
  public static final String OBJECT_TYPE     = "topBarMenuCard";

  public static final String IMAGE_REFUSED   = "layout.topBarMenu.cardImageRefused";

  public static final String IMAGE_NOT_SAVED = "layout.topBarMenu.cardImageNotSaved";

  /** In bytes, as the settings drawer says: every visitor loads the image */
  public static final long     MAX_IMAGE_SIZE    = 2l * 1024 * 1024;

  private static final Pattern MENU_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  /** Not a slash: the object id is a segment of the attachment's URL */
  private static final String SEPARATOR      = ":";

  private static final int   MAX_PAGE_NAME   = 200;

  private static final Log   LOG             = ExoLogger.getLogger(TopBarMenuCardImageService.class);

  @Autowired
  private AttachmentService  attachmentService;

  @Autowired
  private MetadataService    metadataService;

  @Autowired
  private FileService        fileService;

  @Autowired
  private IdentityManager    identityManager;

  @Autowired
  private LayoutImageService layoutImageService;

  @Autowired
  private UserACL            userAcl;

  /**
   * Whether a stored menu name can take place in an image's key: a window a
   * site's editor adds to the layout carries the name it was given
   */
  public static boolean isMenuName(String menuName) {
    return menuName != null && MENU_NAME_PATTERN.matcher(menuName).matches();
  }

  /**
   * @param  siteId   the site's storage id
   * @param  menuName the menu's name in its site
   * @param  pageName the first-level page whose submenu shows the card
   * @return          the id of the object the card's image is attached to
   */
  public static String objectId(long siteId, String menuName, String pageName) {
    return siteId + SEPARATOR + menuName + SEPARATOR + pageName;
  }

  /**
   * Refuses the uploads a save can't take, before anything is written
   *
   * @param  images                   upload id by page name, blank to remove
   *                                    the card's image
   * @param  username                 the acting user
   * @throws IllegalArgumentException when an upload is not an image the user
   *                                    staged, or is over {@link #MAX_IMAGE_SIZE}
   */
  public void checkUploads(Map<String, String> images, String username) {
    images.forEach((pageName, uploadId) -> {
      if (StringUtils.isBlank(pageName) || pageName.length() > MAX_PAGE_NAME || pageName.contains("/")
          || StringUtils.isNotBlank(uploadId) && !layoutImageService.isConsumable(uploadId, username, MAX_IMAGE_SIZE)) {
        throw new IllegalArgumentException(IMAGE_REFUSED);
      }
    });
  }

  /**
   * Replaces or removes the image of each given card, as the user, together
   * with the write they belong to: when an image or that write fails, every
   * card keeps the image it had
   *
   * @param  siteId                  the site's storage id
   * @param  menuName                the menu's name in its site
   * @param  images                  upload id by page name, blank to remove
   *                                   the card's image
   * @param  username                the acting user
   * @param  write                   the write that goes with the images, run
   *                                   once they are saved
   * @throws ObjectNotFoundException when the site does not exist, or from the
   *                                   write
   * @throws IllegalAccessException  when the user may not edit the site, or
   *                                   from the write
   * @throws IllegalStateException   when an image could not be saved
   */
  public void saveImages(long siteId,
                         String menuName,
                         Map<String, String> images,
                         String username,
                         LayoutWrite<Void> write) throws ObjectNotFoundException, IllegalAccessException {
    replaceImages(images.keySet().stream().flatMap(pageName -> getImages(objectId(siteId, menuName, pageName))).toList(),
                  created -> {
                    for (Map.Entry<String, String> image : images.entrySet()) {
                      if (StringUtils.isNotBlank(image.getValue())) {
                        created.add(saveImage(objectId(siteId, menuName, image.getKey()), image.getValue(), username));
                      }
                    }
                    write.run();
                  });
  }

  /**
   * Copies every card image of a site to another one, all of them or none,
   * each copy keeping its image's author: a site made from a template has no
   * acting user
   *
   * @param  sourceSiteId          the site copied
   * @param  targetSiteId          the site that receives the images
   * @throws IllegalStateException when an image could not be copied
   */
  public void copySiteImages(long sourceSiteId, long targetSiteId) {
    copyImages(getSiteImages(sourceSiteId), sourceSiteId, targetSiteId);
  }

  /**
   * Makes the images of a live site those of the draft just published, all of
   * them or none. The images of a menu the published layout no longer holds
   * are deleted.
   *
   * @param  draftSiteId           the draft published
   * @param  liveSiteId            the live site
   * @param  menuNames             the names of the menus of the published
   *                                 layout
   * @throws IllegalStateException when an image could not be copied
   */
  public void publishImages(long draftSiteId, long liveSiteId, Set<String> menuNames) {
    copyImages(getSiteImages(draftSiteId).stream()
                                         .filter(image -> menuNames.contains(image.getObjectId().split(SEPARATOR, 3)[1]))
                                         .toList(),
               draftSiteId,
               liveSiteId);
  }

  /**
   * @param siteId the storage id of a removed site, whose images are deleted
   */
  public void deleteSiteImages(long siteId) {
    getSiteImages(siteId).forEach(this::deleteImage);
  }

  private void copyImages(List<MetadataItem> images, long sourceSiteId, long targetSiteId) {
    try {
      replaceImages(getSiteImages(targetSiteId).stream().map(CardImage::new).toList(), created -> {
        // a card may hold two images, a replaced one that could not be deleted: a copy takes them all at once
        Collection<MetadataItem> cards = images.stream()
                                               .collect(Collectors.toMap(MetadataItem::getObjectId,
                                                                         Function.identity(),
                                                                         (older, newer) -> newer,
                                                                         LinkedHashMap::new))
                                               .values();
        for (MetadataItem image : cards) {
          created.add(copyImage(image, targetSiteId + StringUtils.removeStart(image.getObjectId(), String.valueOf(sourceSiteId))));
        }
      });
    } catch (ObjectNotFoundException | IllegalAccessException e) {
      // no copy checks a right
      throw new IllegalStateException(IMAGE_NOT_SAVED, e);
    }
  }

  /**
   * @param replaced the images to delete once the write is done
   * @param write    adds to the list each image it creates, for them to be
   *                   deleted when it fails
   */
  private void replaceImages(List<CardImage> replaced, ImagesWrite write) throws ObjectNotFoundException, IllegalAccessException {
    List<CardImage> created = new ArrayList<>();
    boolean written = false;
    try {
      write.run(created);
      written = true;
    } finally {
      (written ? replaced : created).forEach(this::deleteImage);
    }
  }

  private CardImage saveImage(String objectId, String uploadId, String username) throws ObjectNotFoundException,
                                                                                  IllegalAccessException {
    List<String> before = attachmentService.getAttachmentFileIds(OBJECT_TYPE, objectId);
    Identity identity = userAcl.getUserIdentity(username);
    FileAttachmentResourceList list = new FileAttachmentResourceList();
    list.setObjectType(OBJECT_TYPE);
    list.setObjectId(objectId);
    list.setUserIdentityId(getUserIdentityId(username));
    list.setUploadedFiles(new ArrayList<>(List.of(new FileAttachmentObject(null, uploadId, null, null, null, null))));
    list.setAttachedFiles(before.stream().map(fileId -> new FileAttachmentObject(fileId, null, null, null, null, null)).toList());
    try {
      attachmentService.saveAttachments(list, identity);
    } catch (RuntimeException e) {
      LOG.warn("The image of card {} could not be saved by {}", objectId, username, e);
      throw new IllegalStateException(IMAGE_NOT_SAVED);
    }
    return new CardImage(objectId, createdFiles(objectId, before).get(0));
  }

  private CardImage copyImage(MetadataItem image, String targetObjectId) {
    List<String> before = attachmentService.getAttachmentFileIds(OBJECT_TYPE, targetObjectId);
    attachmentService.copyAttachments(OBJECT_TYPE, image.getObjectId(), OBJECT_TYPE, targetObjectId, null, image.getCreatorId());
    List<String> created = createdFiles(targetObjectId, before);
    if (attachmentService.getAttachmentFileIds(OBJECT_TYPE, image.getObjectId()).size() == 1) {
      return new CardImage(targetObjectId, created.get(0));
    }
    // the files are copied in no defined order, and one may be missing: only its content tells the copy of the image
    byte[] content = getContent(image.getMetadata().getName());
    String copy = created.stream().filter(fileId -> content != null && Arrays.equals(content, getContent(fileId))).findFirst().orElse(null);
    created.stream().filter(fileId -> !fileId.equals(copy)).forEach(fileId -> deleteImage(new CardImage(targetObjectId, fileId)));
    if (copy == null) {
      LOG.warn("The image of card {} could not be copied to {}", image.getObjectId(), targetObjectId);
      throw new IllegalStateException(IMAGE_NOT_SAVED);
    }
    return new CardImage(targetObjectId, copy);
  }

  private byte[] getContent(String fileId) {
    try {
      FileItem file = fileService.getFile(Long.parseLong(fileId));
      return file == null ? null : file.getAsByte();
    } catch (Exception e) {
      LOG.warn("The file {} of a card's image could not be read", fileId, e);
      return null; // NOSONAR no content, which is no image's
    }
  }

  /** The attachment service reports or logs the file it could not save: only the stored list tells it */
  private List<String> createdFiles(String objectId, List<String> before) {
    List<String> created = new ArrayList<>(attachmentService.getAttachmentFileIds(OBJECT_TYPE, objectId));
    created.removeAll(before);
    if (created.isEmpty()) {
      LOG.warn("The image of card {} could not be saved", objectId);
      throw new IllegalStateException(IMAGE_NOT_SAVED);
    }
    return created;
  }

  private void deleteImage(MetadataItem image) {
    deleteImage(new CardImage(image));
  }

  private void deleteImage(CardImage image) {
    attachmentService.deleteAttachment(OBJECT_TYPE, image.objectId(), image.fileId());
  }

  private Stream<CardImage> getImages(String objectId) {
    return attachmentService.getAttachmentFileIds(OBJECT_TYPE, objectId)
                            .stream()
                            .map(fileId -> new CardImage(objectId, fileId));
  }

  private List<MetadataItem> getSiteImages(long siteId) {
    return metadataService.getMetadataItemsByMetadataTypeAndObjectIdPrefix(AttachmentService.METADATA_TYPE.getName(),
                                                                           OBJECT_TYPE,
                                                                           siteId + SEPARATOR);
  }

  private long getUserIdentityId(String username) {
    return Long.parseLong(identityManager.getOrCreateUserIdentity(username).getId());
  }

  private record CardImage(String objectId, String fileId) {
    CardImage(MetadataItem image) {
      this(image.getObjectId(), image.getMetadata().getName());
    }
  }

  @FunctionalInterface
  private interface ImagesWrite {
    void run(List<CardImage> created) throws ObjectNotFoundException, IllegalAccessException;
  }

}
