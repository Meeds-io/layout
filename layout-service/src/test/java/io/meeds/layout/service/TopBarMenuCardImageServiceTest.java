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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.file.services.FileService;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.core.manager.IdentityManager;
import org.exoplatform.social.metadata.MetadataService;
import org.exoplatform.social.metadata.model.Metadata;
import org.exoplatform.social.metadata.model.MetadataItem;

/**
 * The uploads refused, and the copies that fail part way, which the attachment
 * service only logs. What a save leaves in the database is
 * {@link TopBarMenuCardImageStorageTest}'s.
 */
@ExtendWith(MockitoExtension.class)
class TopBarMenuCardImageServiceTest {

  private static final String             USER       = "john";

  private static final String             TYPE       = TopBarMenuCardImageService.OBJECT_TYPE;

  /** The stored images: files by object id */
  private final Map<String, List<String>> images     = new TreeMap<>();

  @Mock
  private AttachmentService               attachmentService;

  @Mock
  private MetadataService                 metadataService;

  @Mock
  private FileService                     fileService;

  @Mock
  private IdentityManager                 identityManager;

  @Mock
  private LayoutImageService              layoutImageService;

  @Mock
  private UserACL                         userAcl;

  @InjectMocks
  private TopBarMenuCardImageService      service;

  @BeforeEach
  void setUp() {
    lenient().when(metadataService.getMetadataItemsByMetadataTypeAndObjectIdPrefix(eq("attachments"), eq(TYPE), anyString()))
             .thenAnswer(invocation -> images.entrySet()
                                             .stream()
                                             .filter(entry -> entry.getKey().startsWith(invocation.getArgument(2)))
                                             .flatMap(entry -> entry.getValue().stream().map(file -> item(entry.getKey(), file)))
                                             .toList());
    lenient().when(attachmentService.getAttachmentFileIds(eq(TYPE), anyString()))
             .thenAnswer(invocation -> List.copyOf(images.getOrDefault(invocation.<String> getArgument(1), List.of())));
    lenient().doAnswer(invocation -> images.get(invocation.<String> getArgument(1)).remove(invocation.<String> getArgument(2)))
             .when(attachmentService)
             .deleteAttachment(eq(TYPE), anyString(), anyString());
    lenient().doAnswer(invocation -> {
      String source = images.get(invocation.<String> getArgument(1)).get(0);
      if (!source.equals("unreadable")) {
        put(invocation.getArgument(3), "copy of " + source);
      }
      return null;
    }).when(attachmentService).copyAttachments(eq(TYPE), anyString(), eq(TYPE), anyString(), eq(null), eq(9l));
  }

  @Test
  void refusesAnUploadTheUserDidNotStageAndAPageNameThatIsNotOne() {
    lenient().when(layoutImageService.isConsumable("mine", USER, TopBarMenuCardImageService.MAX_IMAGE_SIZE)).thenReturn(true);
    assertDoesNotThrow(() -> service.checkUploads(Map.of("solutions", "mine", "offers", ""), USER));
    for (Map<String, String> refused : List.of(Map.of("solutions", "theirs"),
                                               Map.of(" ", "mine"),
                                               Map.of("a/b", "mine"),
                                               Map.of("a".repeat(201), "mine"))) {
      assertEquals(TopBarMenuCardImageService.IMAGE_REFUSED,
                   assertThrows(IllegalArgumentException.class, () -> service.checkUploads(refused, USER)).getMessage());
    }
  }

  @Test
  void copiesTheImagesOfTheSiteAndOfNoOther() {
    put("5:menu:solutions", "a");
    put("55:menu:solutions", "other site");
    service.copySiteImages(5l, 8l);
    assertEquals(List.of("copy of a"), images.get("8:menu:solutions"));
    assertEquals(Set.of("5:menu:solutions", "55:menu:solutions", "8:menu:solutions"), images.keySet());
  }

  @Test
  void leavesNoCopyWhenOneOfThemFails() {
    put("5:menu:offers", "a");
    put("5:menu:solutions", "unreadable");
    assertThrows(IllegalStateException.class, () -> service.copySiteImages(5l, 8l));
    assertEquals(List.of(), images.get("8:menu:offers"));
    assertEquals(List.of("a"), images.get("5:menu:offers"));
  }

  @Test
  void keepsEveryImageOnlineWhenOneOfTheDraftsIsNotCopied() {
    put("5:menu:offers", "online");
    put("5:menu:product", "online too");
    put("8:menu:offers", "new");
    put("8:menu:solutions", "unreadable");
    assertThrows(IllegalStateException.class, () -> service.publishImages(8l, 5l, Set.of("menu")));
    assertEquals(List.of("online"), images.get("5:menu:offers"));
    assertEquals(List.of("online too"), images.get("5:menu:product"));
  }

  @Test
  void removesFromTheSiteTheImagesOfAMenuItNoLongerHolds() {
    put("5:gone:offers", "online");
    put("8:gone:offers", "copied");
    put("8:menu:offers", "new");
    service.publishImages(8l, 5l, Set.of("menu"));
    assertEquals(List.of(), images.get("5:gone:offers"));
    assertEquals(List.of("copy of new"), images.get("5:menu:offers"));
  }

  @Test
  void deletesTheImagesOfTheRemovedSiteAndOfNoOther() {
    put("5:menu:solutions", "a");
    put("55:menu:solutions", "b");
    service.deleteSiteImages(5l);
    assertEquals(List.of(), images.get("5:menu:solutions"));
    assertEquals(List.of("b"), images.get("55:menu:solutions"));
  }

  private void put(String objectId, String file) {
    images.computeIfAbsent(objectId, key -> new ArrayList<>()).add(file);
  }

  private static MetadataItem item(String objectId, String file) {
    Metadata metadata = new Metadata();
    metadata.setName(file);
    MetadataItem item = new MetadataItem();
    item.setMetadata(metadata);
    item.setObjectId(objectId);
    item.setCreatorId(9l);
    return item;
  }

}
