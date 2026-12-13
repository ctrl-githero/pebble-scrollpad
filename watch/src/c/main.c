// ScrollPad — universal short-video remote for Pebble Time 2 / Round 2.
//
// Gestures (raw TouchService, own decoding; Recognizer API not used):
//   swipe up    -> next video
//   swipe down  -> previous video
//   tap         -> pause / play   (sent after double-tap window expires)
//   double-tap  -> like
// Buttons:
//   Up / Down   -> volume up / down (repeat while held)
//   Select      -> pause / play (immediate, no double-tap wait)
//   Back        -> exit (default)
//
// Commands go via AppMessage key Cmd (10000, uint8 code) through the
// Pebble phone app over Bluetooth to the Android companion
// (PebbleKit Android 2, com.caliperman.videoremote), which replies
// with Status (10001, cstring "OK ..."/"ERR ...").
// Codes: 1 next, 2 prev, 3 tap, 4 like, 5 vol_up, 6 vol_down.

#include <pebble.h>

#define SWIPE_MIN_DY      40    // px vertical travel to count as swipe
#define TAP_MAX_MOVE      25    // px max travel to still count as tap
#define TAP_MAX_MS        350   // max touch duration for a tap
#define DOUBLE_TAP_MS     320   // window after first tap to catch second
#define STATUS_HOLD_MS    4000

static Window *s_window;
static Layer *s_canvas;

static char s_last_action[32] = "Ready";
static char s_status[64] = "Connecting...";
static char s_send_result[64] = "send: -";
static bool s_status_ok = false;
static int s_ack_count = 0, s_nack_count = 0, s_fail_count = 0;
static int s_status_count = 0, s_drop_count = 0;
static char s_pending_label[32] = "";
// UI flash: highlight the triggered hint briefly after each action.
static int s_flash_cmd = -1;
static AppTimer *s_flash_timer = NULL;
static int s_overlay_step = 0;
static AppTimer *s_overlay_timer = NULL;
#define FLASH_MS 650
#define ACCENT GColorPictonBlue

// Touch tracking
static bool s_touching = false;
static int16_t s_start_x, s_start_y, s_last_x, s_last_y;
static uint32_t s_touch_start_ms = 0;

// Pending single tap (waiting to see if it becomes a double-tap)
static AppTimer *s_tap_timer = NULL;
// Settings (Clay config page, persisted): like vibration
// 0 off, 1 light (default), 2 standard, 3 strong.
static int s_like_vibe = 1;
static bool s_quiet_remind = false;
#define PERSIST_LIKE_VIBE 1
#define PERSIST_QUIET_REMIND 2
static void like_vibrate(void) {
  if (quiet_time_is_active()) return;
  static const uint32_t light[] = {35};
  static const uint32_t strong[] = {180, 80, 180};
  switch (s_like_vibe) {
    case 0: break;
    case 2: vibes_short_pulse(); break;
    case 3: vibes_enqueue_custom_pattern((VibePattern){strong, 3}); break;
    default: vibes_enqueue_custom_pattern((VibePattern){light, 1}); break;
  }
}

static uint32_t now_ms(void) {
  time_t sec;
  uint16_t ms;
  time_ms(&sec, &ms);
  return (uint32_t)sec * 1000 + ms;
}

static void set_action(const char *label) {
  snprintf(s_last_action, sizeof(s_last_action), "%s", label);
  layer_mark_dirty(s_canvas);
}

enum { CMD_HELLO = 0, CMD_NEXT, CMD_PREV, CMD_TAP, CMD_LIKE, CMD_VOL_UP, CMD_VOL_DOWN };

static void flash_timer_cb(void *data) {
  s_flash_timer = NULL;
  s_flash_cmd = -1;
  if (s_overlay_timer) {
    app_timer_cancel(s_overlay_timer);
    s_overlay_timer = NULL;
  }
  layer_mark_dirty(s_canvas);
}

static void overlay_tick_cb(void *data);
static void flash(int cmd) {
  bool same_vol = (cmd == s_flash_cmd) &&
                  (cmd == CMD_VOL_UP || cmd == CMD_VOL_DOWN);
  s_flash_cmd = cmd;
  if (s_flash_timer) app_timer_cancel(s_flash_timer);
  s_flash_timer = app_timer_register(FLASH_MS, flash_timer_cb, NULL);
  if (cmd == CMD_VOL_UP || cmd == CMD_VOL_DOWN) {
    // Long-press repeat re-fires every 250ms; keep the bar animation
    // running instead of resetting it to empty on every repeat.
    if (!same_vol) s_overlay_step = 2;
    if (!s_overlay_timer) {
      s_overlay_timer = app_timer_register(70, overlay_tick_cb, NULL);
    }
  } else if (s_overlay_timer) {
    app_timer_cancel(s_overlay_timer);
    s_overlay_timer = NULL;
  }
}

static const char *result_name(AppMessageResult r) {
  switch (r) {
    case APP_MSG_OK: return "OK";
    case APP_MSG_SEND_TIMEOUT: return "SEND_TIMEOUT";
    case APP_MSG_SEND_REJECTED: return "SEND_REJECTED(NACK)";
    case APP_MSG_NOT_CONNECTED: return "NOT_CONNECTED";
    case APP_MSG_APP_NOT_RUNNING: return "APP_NOT_RUNNING";
    case APP_MSG_INVALID_ARGS: return "INVALID_ARGS";
    case APP_MSG_BUSY: return "BUSY";
    case APP_MSG_BUFFER_OVERFLOW: return "BUFFER_OVERFLOW";
    case APP_MSG_ALREADY_RELEASED: return "ALREADY_RELEASED";
    case APP_MSG_CALLBACK_ALREADY_REGISTERED: return "CB_REGISTERED";
    case APP_MSG_CALLBACK_NOT_REGISTERED: return "CB_NOT_REGISTERED";
    case APP_MSG_OUT_OF_MEMORY: return "OUT_OF_MEMORY";
    case APP_MSG_CLOSED: return "CLOSED";
    case APP_MSG_INTERNAL_ERROR: return "INTERNAL_ERROR";
    default: return "UNKNOWN";
  }
}

static void send_cmd_v(uint8_t cmd, const char *label, bool vibrate) {
  flash(cmd);
  set_action(label);
  snprintf(s_pending_label, sizeof(s_pending_label), "%s", label);
  DictionaryIterator *iter;
  AppMessageResult res = app_message_outbox_begin(&iter);
  if (res != APP_MSG_OK) {
    s_fail_count++;
    snprintf(s_send_result, sizeof(s_send_result), "send FAIL %s f%d",
             result_name(res), s_fail_count);
    layer_mark_dirty(s_canvas);
    return;
  }
  dict_write_uint8(iter, MESSAGE_KEY_Cmd, cmd);
  res = app_message_outbox_send();
  snprintf(s_send_result, sizeof(s_send_result), "sending %s (%s)",
           label, result_name(res));
  layer_mark_dirty(s_canvas);
  if (vibrate) like_vibrate();  // double-tap like only (Jay)
}

static void outbox_sent(DictionaryIterator *iter, void *context) {
  s_ack_count++;
  snprintf(s_send_result, sizeof(s_send_result), "ACK %s a%d n%d f%d",
           s_pending_label, s_ack_count, s_nack_count, s_fail_count);
  layer_mark_dirty(s_canvas);
}

static void outbox_failed(DictionaryIterator *iter,
                          AppMessageResult reason, void *context) {
  if (reason == APP_MSG_SEND_REJECTED) s_nack_count++; else s_fail_count++;
  snprintf(s_send_result, sizeof(s_send_result), "%s %s a%d n%d f%d",
           result_name(reason), s_pending_label,
           s_ack_count, s_nack_count, s_fail_count);
  layer_mark_dirty(s_canvas);
}

static void inbox_dropped(AppMessageResult reason, void *context) {
  s_drop_count++;
  snprintf(s_status, sizeof(s_status), "inbox dropped %s d%d",
           result_name(reason), s_drop_count);
  s_status_ok = false;
  layer_mark_dirty(s_canvas);
}

static void send_cmd(uint8_t cmd, const char *label) {
  send_cmd_v(cmd, label, false);
}

static void tap_timer_cb(void *data) {
  s_tap_timer = NULL;
  send_cmd(CMD_TAP, "Pause / Play");
}

static void handle_tap(void) {
  if (s_tap_timer) {
    // Second tap inside the window -> like.
    app_timer_cancel(s_tap_timer);
    s_tap_timer = NULL;
    send_cmd_v(CMD_LIKE, "Like", true);
  } else {
    set_action("Tap...");
    s_tap_timer = app_timer_register(DOUBLE_TAP_MS, tap_timer_cb, NULL);
  }
}

static void touch_handler(const TouchEvent *event, void *context) {
  switch (event->type) {
    case TouchEvent_Touchdown:
      s_touching = true;
      s_start_x = s_last_x = event->x;
      s_start_y = s_last_y = event->y;
      s_touch_start_ms = now_ms();
      break;
    case TouchEvent_PositionUpdate:
      if (s_touching) {
        s_last_x = event->x;
        s_last_y = event->y;
      }
      break;
    case TouchEvent_Liftoff: {
      if (!s_touching) break;
      s_touching = false;
      int dy = (int)s_last_y - (int)s_start_y;
      int dx = (int)s_last_x - (int)s_start_x;
      uint32_t dur = now_ms() - s_touch_start_ms;
      if (dy <= -SWIPE_MIN_DY && -dy > (dx < 0 ? -dx : dx)) {
        if (s_tap_timer) { app_timer_cancel(s_tap_timer); s_tap_timer = NULL; }
        send_cmd(CMD_NEXT, "Next");
      } else if (dy >= SWIPE_MIN_DY && dy > (dx < 0 ? -dx : dx)) {
        if (s_tap_timer) { app_timer_cancel(s_tap_timer); s_tap_timer = NULL; }
        send_cmd(CMD_PREV, "Previous");
      } else if ((dx < 0 ? -dx : dx) <= TAP_MAX_MOVE &&
                 (dy < 0 ? -dy : dy) <= TAP_MAX_MOVE && dur <= TAP_MAX_MS) {
        handle_tap();
      }
      break;
    }
  }
}

static void up_click(ClickRecognizerRef recognizer, void *context) {
  send_cmd(CMD_VOL_UP, "Volume +");
}
static void down_click(ClickRecognizerRef recognizer, void *context) {
  send_cmd(CMD_VOL_DOWN, "Volume -");
}
static void select_click(ClickRecognizerRef recognizer, void *context) {
  if (s_tap_timer) { app_timer_cancel(s_tap_timer); s_tap_timer = NULL; }
  send_cmd(CMD_TAP, "Pause / Play");
}

static void click_config(void *context) {
  window_single_repeating_click_subscribe(BUTTON_ID_UP, 250, up_click);
  window_single_repeating_click_subscribe(BUTTON_ID_DOWN, 250, down_click);
  window_single_click_subscribe(BUTTON_ID_SELECT, select_click);
  // Back keeps its default behaviour (exit).
}

static void inbox_received(DictionaryIterator *iter, void *context) {
  Tuple *lv = dict_find(iter, MESSAGE_KEY_LikeVibe);
  if (lv) {
    int v = (lv->type == TUPLE_CSTRING) ? atoi(lv->value->cstring)
                                        : (int)lv->value->int32;
    if (v >= 0 && v <= 3) {
      s_like_vibe = v;
      persist_write_int(PERSIST_LIKE_VIBE, v);
      like_vibrate();  // preview the chosen strength
    }
  }
  Tuple *qr = dict_find(iter, MESSAGE_KEY_QuietRemind);
  if (qr) {
    s_quiet_remind = (qr->type == TUPLE_CSTRING)
        ? (strcmp(qr->value->cstring, "true") == 0)
        : (qr->value->int32 != 0);
    persist_write_bool(PERSIST_QUIET_REMIND, s_quiet_remind);
  }
  Tuple *t = dict_find(iter, MESSAGE_KEY_Status);
  if (t && t->type == TUPLE_CSTRING) {
    // Format from companion: "OK <text>" or "ERR <text>"
    const char *v = t->value->cstring;
    s_status_count++;
    s_status_ok = (strncmp(v, "OK", 2) == 0);
    // Clean status: "OK PONG" -> "Connected", "OK next sent" -> "OK next",
    // errors shown as-is after the ERR prefix.
    if (strncmp(v, "OK PONG", 7) == 0 || strncmp(v, "OK pkjs", 7) == 0) {
      snprintf(s_status, sizeof(s_status), "Connected");
    } else if (s_status_ok) {
      char word[24] = "";
      const char *p = v + 3;
      int i = 0;
      while (p[i] && p[i] != ' ' && i < 23) { word[i] = p[i]; i++; }
      word[i] = '\0';
      snprintf(s_status, sizeof(s_status), "OK %s", word);
    } else if (strncmp(v, "ERR ", 4) == 0) {
      snprintf(s_status, sizeof(s_status), "%s", v + 4);
    } else {
      snprintf(s_status, sizeof(s_status), "%s", v);
    }
    layer_mark_dirty(s_canvas);
  }
}

static void draw_chevron(GContext *ctx, int cx, int cy, bool up, GColor color, int half_w) {
  graphics_context_set_stroke_color(ctx, color);
  graphics_context_set_stroke_width(ctx, 4);
  int tip = up ? cy - 7 : cy + 7;
  int wing = up ? cy + 7 : cy - 7;
  graphics_draw_line(ctx, GPoint(cx - half_w, wing), GPoint(cx, tip));
  graphics_draw_line(ctx, GPoint(cx, tip), GPoint(cx + half_w, wing));
}

static void draw_double_chevron(GContext *ctx, int cx, int cy, bool up, bool active) {
  // Two stacked chevrons = swipe direction; accent + filled glow when fired.
  GColor c1 = active ? ACCENT : GColorLightGray;
  GColor c2 = active ? GColorWhite : GColorDarkGray;
  int off = up ? -9 : 9;
  draw_chevron(ctx, cx, cy + off, up, c2, 16);
  draw_chevron(ctx, cx, cy - off, up, c1, 16);
}

static void draw_heart(GContext *ctx, int cx, int cy, GColor color) {
  graphics_context_set_fill_color(ctx, color);
  graphics_fill_circle(ctx, GPoint(cx - 5, cy - 3), 6);
  graphics_fill_circle(ctx, GPoint(cx + 5, cy - 3), 6);
  GPathInfo tri = {3, (GPoint[]){{cx - 10, cy - 1}, {cx + 10, cy - 1}, {cx, cy + 11}}};
  GPath *path = gpath_create(&tri);
  gpath_draw_filled(ctx, path);
  gpath_destroy(path);
}

// Volume overlay (Jay's pick): no persistent badges; Up/Down pops a
// phone-HUD-style vertical bar on the right edge for FLASH_MS
// (sustained while the button repeats). Fill animates in the pressed
// direction only — the watch does not know the phone's volume level,
// so no absolute level is shown.
static void overlay_tick_cb(void *data) {
  s_overlay_timer = NULL;
  if (s_flash_cmd == CMD_VOL_UP || s_flash_cmd == CMD_VOL_DOWN) {
    s_overlay_step++;
    layer_mark_dirty(s_canvas);
    s_overlay_timer = app_timer_register(70, overlay_tick_cb, NULL);
  }
}

static void draw_plus_minus(GContext *ctx, int cx, int cy, bool plus,
                            GColor color) {
  graphics_context_set_stroke_color(ctx, color);
  graphics_context_set_stroke_width(ctx, 3);
  graphics_draw_line(ctx, GPoint(cx - 5, cy), GPoint(cx + 5, cy));
  if (plus) graphics_draw_line(ctx, GPoint(cx, cy - 5), GPoint(cx, cy + 5));
}

static void draw_volume_overlay(GContext *ctx, int w, int h, bool plus) {
  bool round = (w == h);
  // Slim panel hugging the right edge; inset further on round so it
  // follows the curve instead of clipping into it.
  int pw = 34;
  int ph = round ? 146 : 172;
  int px = round ? w - pw - 24 : w - pw - 6;
  int py = (h - ph) / 2;
  graphics_context_set_fill_color(ctx, GColorOxfordBlue);
  graphics_fill_rect(ctx, GRect(px, py, pw, ph), 17, GCornersAll);
  graphics_context_set_stroke_color(ctx, ACCENT);
  graphics_context_set_stroke_width(ctx, 2);
  graphics_draw_round_rect(ctx, GRect(px, py, pw, ph), 17);

  int cx = px + pw / 2;
  // + at the top end, - at the bottom end; pressed direction accents.
  draw_plus_minus(ctx, cx, py + 16, true, plus ? ACCENT : GColorLightGray);
  draw_plus_minus(ctx, cx, py + ph - 16, false,
                  plus ? GColorLightGray : ACCENT);

  // Vertical segmented track between the glyphs.
  int segs = round ? 8 : 10, seg_h = 9, gap = 3;
  int total = segs * seg_h + (segs - 1) * gap;
  int bx = cx - 7, by = py + (ph - total) / 2;
  int cycle = s_overlay_step % (segs + 3);
  int lit = plus ? cycle : segs - cycle;
  if (lit < 0) lit = 0;
  if (lit > segs) lit = segs;
  for (int i = 0; i < segs; i++) {
    // i = 0 is the bottom segment; fill rises for +, drains for -.
    int sy = by + total - seg_h - i * (seg_h + gap);
    graphics_context_set_fill_color(ctx, i < lit ? ACCENT : GColorDarkGray);
    graphics_fill_rect(ctx, GRect(bx, sy, 14, seg_h), 3, GCornersAll);
  }
}

static void canvas_update(Layer *layer, GContext *ctx) {
  GRect b = layer_get_bounds(layer);
  int w = b.size.w, h = b.size.h;
  bool round = (w == h);
  int cx = w / 2;

  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, b, 0, GCornerNone);

  // Thin accent arc crowning the top (round) / rule under title (rect).
  int title_y = round ? 30 : 12;
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, "SCROLLPAD",
                     fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD),
                     GRect(0, title_y, w, 18), GTextOverflowModeTrailingEllipsis,
                     GTextAlignmentCenter, NULL);
  graphics_context_set_fill_color(ctx, ACCENT);
  graphics_fill_rect(ctx, GRect(cx - 14, title_y + 19, 28, 3), 1, GCornersAll);

  // Swipe hints: double chevrons top (next) and bottom (previous).
  int chev_top = round ? 78 : 54;
  int chev_bot = round ? h - 74 : h - 72;
  draw_double_chevron(ctx, cx, chev_top, true, s_flash_cmd == CMD_NEXT);
  draw_double_chevron(ctx, cx, chev_bot, false, s_flash_cmd == CMD_PREV);

  // Centre kept empty (Jay: ring + action word were meaningless);
  // only the like heart flashes here on double-tap.
  if (s_flash_cmd == CMD_LIKE) {
    draw_heart(ctx, cx, h / 2, GColorDarkCandyAppleRed);
  }


  // Clean status pill at the bottom: dot + short text, centred.
  int pill_y = round ? h - 40 : h - 30;
  GFont sf = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  GSize ts = graphics_text_layout_get_content_size(
      s_status, sf, GRect(0, 0, w, 20),
      GTextOverflowModeTrailingEllipsis, GTextAlignmentLeft);
  int pill_w = ts.w + 30;
  if (pill_w > w - 24) pill_w = w - 24;
  int pill_x = cx - pill_w / 2;
  graphics_context_set_fill_color(ctx, GColorOxfordBlue);
  graphics_fill_rect(ctx, GRect(pill_x, pill_y, pill_w, 22), 11, GCornersAll);
  graphics_context_set_fill_color(ctx, s_status_ok ? GColorIslamicGreen
                                                   : GColorDarkCandyAppleRed);
  graphics_fill_circle(ctx, GPoint(pill_x + 13, pill_y + 11), 4);
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, s_status, sf,
                     GRect(pill_x + 22, pill_y + 2, pill_w - 26, 18),
                     GTextOverflowModeTrailingEllipsis,
                     GTextAlignmentLeft, NULL);

  if (s_flash_cmd == CMD_VOL_UP || s_flash_cmd == CMD_VOL_DOWN) {
    draw_volume_overlay(ctx, w, h, s_flash_cmd == CMD_VOL_UP);
  }
}

static void window_load(Window *window) {
  Layer *root = window_get_root_layer(window);
  s_canvas = layer_create(layer_get_bounds(root));
  layer_set_update_proc(s_canvas, canvas_update);
  layer_add_child(root, s_canvas);
  if (!touch_service_is_enabled()) {
    snprintf(s_status, sizeof(s_status), "Touch unavailable");
  }
}

static void window_unload(Window *window) {
  layer_destroy(s_canvas);
}

static void hello_timer_cb(void *data) {
  send_cmd(CMD_HELLO, "Hello");
}

static void init(void) {
  s_window = window_create();
  window_set_click_config_provider(s_window, click_config);
  window_set_window_handlers(s_window, (WindowHandlers){
    .load = window_load,
    .unload = window_unload,
  });

  app_message_register_inbox_received(inbox_received);
  app_message_register_inbox_dropped(inbox_dropped);
  app_message_register_outbox_sent(outbox_sent);
  app_message_register_outbox_failed(outbox_failed);
  app_message_open(256, 256);

  touch_service_subscribe(touch_handler, NULL);

  if (persist_exists(PERSIST_LIKE_VIBE))
    s_like_vibe = persist_read_int(PERSIST_LIKE_VIBE);
  if (persist_exists(PERSIST_QUIET_REMIND))
    s_quiet_remind = persist_read_bool(PERSIST_QUIET_REMIND);
  // No API exists to enable Quiet Time from a watchapp
  // (quiet_time_is_active() is read-only); optionally remind instead.
  if (s_quiet_remind && !quiet_time_is_active())
    snprintf(s_status, sizeof(s_status), "Quiet Time off");
  window_stack_push(s_window, true);
  // HELLO ping so the phone replies PONG and both sides show life signs.
  app_timer_register(600, hello_timer_cb, NULL);
}

static void deinit(void) {
  if (s_tap_timer) app_timer_cancel(s_tap_timer);
  if (s_flash_timer) app_timer_cancel(s_flash_timer);
  if (s_overlay_timer) app_timer_cancel(s_overlay_timer);
  touch_service_unsubscribe();
  window_destroy(s_window);
}

int main(void) {
  init();
  app_event_loop();
  deinit();
  return 0;
}
