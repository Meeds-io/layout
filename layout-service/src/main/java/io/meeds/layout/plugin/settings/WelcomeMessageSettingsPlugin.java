/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.plugin.settings;

import static io.meeds.layout.util.ApplicationSettingsUtils.booleanSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.enumSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.integerSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.notAccepted;
import static io.meeds.layout.util.ApplicationSettingsUtils.objectSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.toBoolean;
import static io.meeds.layout.util.ApplicationSettingsUtils.toInt;
import static io.meeds.layout.util.ApplicationSettingsUtils.toObject;
import static io.meeds.layout.util.ApplicationSettingsUtils.toTranslations;
import static io.meeds.layout.util.ApplicationSettingsUtils.toValue;
import static io.meeds.layout.util.ApplicationSettingsUtils.translationsSchema;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.ALIGNMENT_CENTER;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.ALIGNMENT_LEFT;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.ALIGNMENT_RIGHT;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.AVATAR_ABOVE;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.AVATAR_BEFORE;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.DEFAULT_TEXT;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.MAX_AVATAR_SIZE;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.MAX_CUSTOM_TEXT_LENGTH;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.MAX_SUBTITLE_LENGTH;
import static io.meeds.social.welcome.model.WelcomeMessageDeviceSettings.MIN_AVATAR_SIZE;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.meeds.social.welcome.model.WelcomeMessageDeviceSettings;
import io.meeds.social.welcome.model.WelcomeMessageSettings;
import io.meeds.social.welcome.plugin.WelcomeMessageHiddenApplicationPlugin;

/**
 * Configures a Welcome Message window as its settings drawer does
 */
@Component
public class WelcomeMessageSettingsPlugin extends JsonPreferenceSettingsPlugin<WelcomeMessageSettings> {

  public static final String        DESKTOP          = "desktop";

  public static final String        MOBILE           = "mobile";

  public static final String        SHOW_AVATAR      = "show_avatar";

  public static final String        AVATAR_SIZE      = "avatar_size";

  public static final String        AVATAR_POSITION  = "avatar_position";

  public static final String        SHOW_TEXT        = "show_text";

  public static final String        TEXT             = "text";

  public static final String        CUSTOM_TEXT      = "custom_text";

  public static final String        SHOW_FIRST_NAME  = "show_first_name";

  public static final String        SHOW_DATE        = "show_date";

  public static final String        SHOW_SUBTITLE    = "show_subtitle";

  public static final String        SUBTITLE         = "subtitle";

  public static final String        ALIGNMENT        = "alignment";

  /** The step of the drawer's avatar size */
  private static final int          AVATAR_SIZE_STEP = 8;

  private static final String       CUSTOM           = "custom";

  private static final List<String> AVATAR_POSITIONS = List.of(AVATAR_ABOVE, AVATAR_BEFORE);

  private static final List<String> TEXTS            = List.of(DEFAULT_TEXT, "hi", "welcome", CUSTOM);

  private static final List<String> ALIGNMENTS       = List.of(ALIGNMENT_LEFT, ALIGNMENT_CENTER, ALIGNMENT_RIGHT);

  @Override
  public String getPortletName() {
    return "WelcomeMessage";
  }

  @Override
  public Map<String, Object> getSettingsSchema() {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put(ALLOW_HIDING,
                   booleanSchema("Lets each user hide the message for themselves; false shows it again to those who hid it"));
    properties.put(DESKTOP, deviceSchema("What the message shows on a desktop, an option omitted keeping its value"));
    properties.put(MOBILE, deviceSchema("What the message shows on a mobile, an option omitted keeping its value"));
    return objectSchema(properties, null);
  }

  @Override
  protected WelcomeMessageSettings parse(String json) {
    return WelcomeMessageSettings.parse(json);
  }

  @Override
  protected String getHiddenApplicationType() {
    return WelcomeMessageHiddenApplicationPlugin.APPLICATION_TYPE;
  }

  @Override
  protected boolean isHidingAllowed(WelcomeMessageSettings settings) {
    return settings.getAllowHiding();
  }

  @Override
  protected void setHidingAllowed(WelcomeMessageSettings settings, boolean allowed) {
    settings.setAllowHiding(allowed);
  }

  @Override
  protected Map<String, Object> toOptions(WelcomeMessageSettings settings, String username) {
    Map<String, Object> options = new LinkedHashMap<>();
    options.put(ALLOW_HIDING, settings.getAllowHiding());
    options.put(DESKTOP, toOptions(settings.getDesktop()));
    options.put(MOBILE, toOptions(settings.getMobile()));
    return options;
  }

  @Override
  protected WelcomeMessageSettings merge(WelcomeMessageSettings stored, Map<String, Object> options, String username) {
    WelcomeMessageSettings settings = new WelcomeMessageSettings(stored.getAllowHiding(), stored.getDesktop(), stored.getMobile());
    options.forEach((option, value) -> {
      switch (option) {
      case ALLOW_HIDING -> settings.setAllowHiding(toBoolean(value, option));
      case DESKTOP -> settings.setDesktop(merge(stored.getDesktop(), value, option));
      case MOBILE -> settings.setMobile(merge(stored.getMobile(), value, option));
      default -> throw notAccepted(option);
      }
    });
    return settings;
  }

  private WelcomeMessageDeviceSettings merge(WelcomeMessageDeviceSettings stored, Object value, String device) {
    WelcomeMessageDeviceSettings settings = new WelcomeMessageDeviceSettings(stored.getShowAvatar(),
                                                                             stored.getAvatarSize(),
                                                                             stored.getAvatarPosition(),
                                                                             stored.getShowText(),
                                                                             stored.getText(),
                                                                             stored.getCustomText(),
                                                                             stored.getShowFirstName(),
                                                                             stored.getShowDate(),
                                                                             stored.getShowSubtitle(),
                                                                             stored.getSubtitle(),
                                                                             stored.getAlignment());
    toObject(value, device).forEach((key, item) -> {
      String option = device + "." + key;
      switch (key) {
      case SHOW_AVATAR -> settings.setShowAvatar(toBoolean(item, option));
      case AVATAR_SIZE -> settings.setAvatarSize(toAvatarSize(item, option, stored.getAvatarSize()));
      case AVATAR_POSITION -> settings.setAvatarPosition(toValue(item, option, AVATAR_POSITIONS));
      case SHOW_TEXT -> settings.setShowText(toBoolean(item, option));
      case TEXT -> settings.setText(toValue(item, option, TEXTS));
      case CUSTOM_TEXT ->
        settings.setCustomText(toTranslations(item, option, MAX_CUSTOM_TEXT_LENGTH, getLanguages(stored.getCustomText())));
      case SHOW_FIRST_NAME -> settings.setShowFirstName(toBoolean(item, option));
      case SHOW_DATE -> settings.setShowDate(toBoolean(item, option));
      case SHOW_SUBTITLE -> settings.setShowSubtitle(toBoolean(item, option));
      case SUBTITLE ->
        settings.setSubtitle(toTranslations(item, option, MAX_SUBTITLE_LENGTH, getLanguages(stored.getSubtitle())));
      case ALIGNMENT -> settings.setAlignment(toValue(item, option, ALIGNMENTS));
      default -> throw notAccepted(option);
      }
    });
    // The text in the default language is the one shown when a translation is missing
    if (!settings.equals(stored) && Boolean.TRUE.equals(settings.getShowText()) && CUSTOM.equals(settings.getText())
        && !settings.getCustomText().containsKey(getDefaultLanguage())) {
      throw notAccepted(device + "." + CUSTOM_TEXT);
    }
    return settings;
  }

  private int toAvatarSize(Object value, String option, int stored) {
    int size = toInt(value, option, MIN_AVATAR_SIZE, MAX_AVATAR_SIZE);
    if (size != stored && size % AVATAR_SIZE_STEP != 0) {
      throw notAccepted(option);
    }
    return size;
  }

  private Map<String, Object> toOptions(WelcomeMessageDeviceSettings settings) {
    Map<String, Object> options = new LinkedHashMap<>();
    options.put(SHOW_AVATAR, settings.getShowAvatar());
    options.put(AVATAR_SIZE, settings.getAvatarSize());
    options.put(AVATAR_POSITION, settings.getAvatarPosition());
    options.put(SHOW_TEXT, settings.getShowText());
    options.put(TEXT, settings.getText());
    options.put(CUSTOM_TEXT, settings.getCustomText());
    options.put(SHOW_FIRST_NAME, settings.getShowFirstName());
    options.put(SHOW_DATE, settings.getShowDate());
    options.put(SHOW_SUBTITLE, settings.getShowSubtitle());
    options.put(SUBTITLE, settings.getSubtitle());
    options.put(ALIGNMENT, settings.getAlignment());
    return options;
  }

  private Map<String, Object> deviceSchema(String description) {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put(SHOW_AVATAR, booleanSchema("Shows the user's avatar"));
    properties.put(AVATAR_SIZE, integerSchema(MIN_AVATAR_SIZE, MAX_AVATAR_SIZE, "Avatar size in pixels, a multiple of " + AVATAR_SIZE_STEP));
    properties.put(AVATAR_POSITION, enumSchema(AVATAR_POSITIONS, "Avatar above all the lines of the message or before them"));
    properties.put(SHOW_TEXT, booleanSchema("Shows the welcome text"));
    properties.put(TEXT, enumSchema(TEXTS, "Welcome text, translated by the platform but for custom, which shows custom_text"));
    properties.put(CUSTOM_TEXT,
                   translationsSchema(MAX_CUSTOM_TEXT_LENGTH,
                                      "Text per language tag, replacing every language; required in the platform's default"
                                          + " language when text is custom and shown; {} removes it"));
    properties.put(SHOW_FIRST_NAME, booleanSchema("Shows the user's first name"));
    properties.put(SHOW_DATE, booleanSchema("Shows today's date above the text, in the user's language"));
    properties.put(SHOW_SUBTITLE, booleanSchema("Shows a line under the text"));
    properties.put(SUBTITLE,
                   translationsSchema(MAX_SUBTITLE_LENGTH,
                                      "Subtitle per language tag, replacing every language; a user whose language is missing gets the"
                                          + " one in the platform's default language; {} shows \"What's up for today?\","
                                          + " translated by the platform"));
    properties.put(ALIGNMENT, enumSchema(ALIGNMENTS, "Side of the application the avatar and every line are aligned to"));
    return objectSchema(properties, description);
  }

}
