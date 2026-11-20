# Test tags

Stable `Modifier.testTag` names for Compose UI tests and e2e (agent-device). Naming: `screen_element`, lower snake
case; indexed rows end in `_<i>` (0-based, in display order). Android exposes tags as resource ids
(`testTagsAsResourceId` on every screen/sheet root via `ScreenScaffold` / `SheetContent`, and
`exposeTestTagsInWindow()` inside dialogs and menus); iOS reads them as accessibility identifiers.

Source of truth is the code; the common UI tests in `feature/src/commonTest` assert most of these.

## Shared patterns (`:core:designsystem`)

| Component | Tags |
|---|---|
| `ScreenScaffold(tag)` | `<tag>` on the screen root |
| `HopcrumbTopBar(tagPrefix)` | `<prefix>_back_button`, `<prefix>_title` |
| `SheetContent` / `SheetScaffold(tag)` | `<tag>` root, `<tag>_title`, `<tag>_close_button` |
| `UndoSnackbarHost(tag)` | `<tag>` (snackbar), `<tag>_action` (Undo) |
| `NoticeCard(tag)` | `<tag>`, `<tag>_action`, `<tag>_secondary_action` |
| `EmptyState(tag)` | `<tag>`, `<tag>_primary`, `<tag>_secondary` |
| `StepRow(tag)` | `<tag>` row, `<tag>_check`, `<tag>_time` (time chip), `<tag>_handle` (drag handle) |
| `PlaceholderScreen(tag)` (debug only) | `<tag>_screen`, `<tag>_title`, `<tag>_back_button`, `<tag>_next_button` |

## O1 Welcome / O2 How it works (`feature/onboarding`)

- `welcome_screen`, `welcome_headline`, `welcome_start_button`, `welcome_skip_button` (Back when `fromSettings`:
  `welcome_back_button`), `welcome_disclaimer_link`, `welcome_disclaimer_close_button`
- `how_it_works_screen`, `how_it_works_back_button`, `how_it_works_skip_button`, `how_it_works_detecting`,
  `how_it_works_variant_text`, `how_it_works_offer`, `how_it_works_wifi_switch`, `how_it_works_notice`,
  `how_it_works_continue_button`, `how_it_works_set_up_button`, `how_it_works_not_now_button`,
  `how_it_works_download_button`, `how_it_works_templates_button`, `how_it_works_offer_highlight` (from the O1b preview)
- O1b Brain dump preview (first run, phones without built-in AI only): `dump_preview_screen`, `dump_preview_back_button`,
  `dump_preview_skip_button`, `dump_preview_field` (read-only example), `dump_preview_template`,
  `dump_preview_continue_button` ("Brain dump" → O2 with the helper highlighted)
- Helper download card on H1: `home_download_card`, `home_download_pause_button`, `home_download_resume_button`,
  `home_download_cancel_button`, `home_download_retry_button`, `home_download_dismiss_button`

## H1 Home (`feature/home`)

- `home_screen`, `home_title`, `home_settings_button`, `home_dump_button`, `home_mic_button`, `home_list`
- `home_unfinished_dump_row`, `home_now_card`, `home_continue_button`, `home_now_finish_time` ("Done around …"),
  `home_time_bar` (decorative time-left bar on the Now card and Ready rows)
- Section headers: `home_section_ready`, `home_section_to_break_down`, `home_resting_header` (toggle),
  `home_done_header` (toggle)
- Rows (one running index across Ready → To break down → Resting → Done): `home_task_row_<i>`,
  `home_break_down_button_<i>`, `home_bring_back_button_<i>`, `home_let_go_button_<i>`, `home_row_menu_<i>`,
  menu items `home_row_done_<i>`, `home_row_remind_<i>`, `home_row_let_go_<i>`
- States: `home_loading`, `home_error`, `home_error_retry_button`, `home_error_export_button`, `home_empty_state`,
  `home_try_example_button`, `home_all_clear`
- Cards: `home_checkin_card` (+ `_action`, `_secondary_action`), `home_plus_card`, `home_plus_open_button`,
  `home_plus_dismiss_button`
- Snackbar: `home_snackbar`, `home_snackbar_action`

## D1 Brain dump (`feature/braindump`)

`dump_screen`, `dump_back_button`, `dump_text_field`, `dump_draft_indicator`, `dump_counter`, `dump_limit_message`,
`dump_try_example_chip`, `dump_mic_button`, `dump_listening`, `dump_mic_message` (+ `_action`), `dump_sorting`,
`dump_continue_button` (Sort it out), `dump_save_one_button`, `dump_cancel_button`
- Gate (no AI tier yet and the helper is still downloading; replaces the field and all dump actions): `dump_gate`,
  `dump_gate_progress`, `dump_gate_template_<index>` (0-based row in the "Start from a template" list),
  `dump_gate_home_button`

## D2 Review tasks (`feature/review`)

`review_screen`, `review_back_button`, `review_list`, `review_intro`, `review_nothing_detected`, `review_sorting`,
`review_cancel_button`, `review_task_row_<i>` (text field), `review_task_menu_<i>`, `review_task_split_<i>`,
`review_task_merge_<i>`, `review_task_delete_<i>`, `review_add_button`, `review_save_button`, `review_snackbar`,
`review_snackbar_action`

## T1 Task detail, T2 template picker, estimate sheet (`feature/task`)

- `task_screen`, `task_back_button`, `task_overflow_button`, menu items `task_menu_<key>` with key in
  `remind`, `split`, `try_again`, `pick_template`, `save_template`, `mark_done`, `let_go`, `report`
- Header: `task_title_field`, `task_notes_toggle`, `task_notes_field`, `task_dump_link`,
  `task_detail_<fewer|regular|tinier>`, `task_replace_dialog`, `task_replace_confirm_button`, `task_replace_keep_button`
- No steps: `task_no_steps`, `task_template_suggestion`, `task_use_template_button`, `task_break_down_button`,
  `task_pick_template_button`, `task_write_own_button`
- Generating / paused: `task_generating_status`, `task_skeleton`, `task_cancel_button`, `task_paused_notice`,
  `task_finish_writing_button`, `task_ready_announcement`
- Steps: `task_step_row_<i>` (+ `_check`, `_time`, `_handle`), `task_step_menu_<i>`, menu items
  `task_step_menu_<i>_<key>` with key in `toggle_done`, `edit`, `add_below`, `make_smaller`, `merge`, `move_up`,
  `move_down`, `delete`; editing: `task_step_edit_field_<i>`, `task_step_edit_done_<i>`
- Make smaller: `task_make_smaller_status`, `task_make_smaller_chip_<0..2>`
- Header: `task_finish_time` ("Done around …")
- List footer: `task_add_step_button`, `task_step_limit_notice`, `task_total_time`, `task_source_label`,
  `task_fallback_notice`, `task_all_done_notice`
- Bottom bar: `task_start_button` (Start / Start step 1 / Continue), `task_mark_done_button`; `task_loading`
- Snackbar: `task_snackbar`, `task_snackbar_action`
- T2: `template_picker_sheet` (+ `_title`, `_close_button`), `template_search_field`, `template_row_<templateId>`,
  `template_pack_<packId>`, `template_no_results`
- Estimate: `estimate_picker_sheet` (+ `_close_button`), `estimate_option_<minutes>` (1, 2, 5, 10, 15, 25, 45),
  `estimate_custom_field`, `estimate_custom_set_button`, `estimate_learned_explain` (only with a learned factor)

## F1 Focus, F2 I'm stuck (`feature/focus`)

- `focus_screen`, `focus_back_button` (End for now), `focus_overflow_button`, menu items `focus_skip_button`,
  `focus_menu_edit`, `focus_menu_all_steps`, `focus_menu_end`, `focus_menu_companion` (checkable "Work with me"),
  `focus_menu_room_sound`; room sound sheet: `room_sound_sheet`, `room_sound_<off|rain|cafe|brown_noise|library>`,
  `room_sound_volume`, `room_sound_done_button`
- Focus companion: `focus_companion` (panel), `focus_companion_bird_<working|resting|napping>`,
  `focus_companion_bubble`, `focus_companion_text`, `focus_companion_dismiss` (start line), `focus_companion_yes`,
  `focus_companion_smaller`, `focus_companion_break` (check-in), `focus_companion_back` (Back to it, on the break)
- `focus_task_title`, `focus_finish_time`, `focus_progress`, `focus_step_text`, `focus_timer` (tap = pause/resume; text alternative in
  its content description), `focus_overtime_text`, `focus_pause_button`, `focus_add_2_button`, `focus_add_5_button`,
  `focus_done_button`, `focus_stuck_button`, `focus_ack`
- Only skipped steps left: `focus_skipped_row_<i>`, `focus_do_this_button_<i>`, `focus_finish_without_button`
- `focus_permission_card` (+ `_action`, `_secondary_action`)
- Edit dialog: `focus_edit_field`, `focus_edit_save_button`, `focus_edit_cancel_button`
- Stuck sheet: `stuck_sheet` (+ `_close_button`), `stuck_nudge_text`, `stuck_make_smaller_button`,
  `stuck_two_minutes_button`, `stuck_skip_button`

## C1 Done moment (`feature/done`)

`done_screen`, `done_line`, `done_task_title`, `done_facts`, `done_estimate_line` (only when learned and clearly
longer), `done_companion_line` ("We did 25 minutes.", companion on), `done_home_button` (Back to my list), `done_whats_next_button`

## R1 Reminder sheet (`feature/reminder`)

`reminder_sheet` (+ `_title`, `_close_button`), `reminder_current`, `reminder_remove_button`,
`reminder_permission_line`, `reminder_notifications_off` (+ `_action` = Turn on), `reminder_schedule_error`,
`reminder_option_<in_one_hour|this_evening|tomorrow_morning|pick_time>`, `reminder_picker_today`,
`reminder_picker_tomorrow`, `reminder_picker_hour_down`, `reminder_picker_hour_up`, `reminder_picker_time`,
`reminder_picker_minute_down`, `reminder_picker_minute_up`, `reminder_picker_set_button`,
`reminder_picker_cancel_button`

## X1 Support card (`feature/support`)

`support_sheet` (+ `_close_button`), `support_title`, `support_line`, `support_call_button`, `support_text_button`
(US/CA only), `support_helpline_button` (other regions), `support_saved_line`, `support_continue_button`

## S1–S6, Licences (`feature/settings`)

- S1: `settings_screen`, `settings_back_button`, `settings_row_<ai|notifications|appearance|data|plus|how_it_works|about>`
- S2: `settings_ai_screen`, `settings_ai_back_button`, `settings_ai_current`,
  `settings_ai_mode_<auto|platform|local|off>`, `settings_ai_builtin_card`, `settings_ai_builtin_status`,
  `settings_ai_setup_button`, `settings_ai_helper_card`, `settings_ai_helper_status`, `settings_ai_download_button`,
  `settings_ai_pause_button`, `settings_ai_resume_button`, `settings_ai_delete_button`, `settings_ai_wifi_only_switch`,
  `settings_ai_licence_button`, `settings_ai_try_button`, `settings_ai_try_result`,
  `settings_ai_mobile_data_confirm_button`, `settings_ai_mobile_data_cancel_button`
- S3: `settings_notifications_screen`, `settings_notifications_back_button`, `settings_notifications_off_notice`
  (+ `_action`), `settings_checkin_switch`, `settings_checkin_time_row`, `settings_quiet_start_row`,
  `settings_quiet_end_row`, `settings_timer_sound_switch`, `settings_vibration_switch`,
  `settings_celebration_sound_switch`, `settings_battery_notice` (+ `_action`), time dialog `settings_time_input`,
  `settings_time_set_button`, `settings_time_cancel_button`
- S4: `settings_appearance_screen`, `settings_appearance_back_button`, `settings_theme_<system|light|dark>`,
  `settings_celebration_<full|subtle|off>`, `settings_timer_digits_switch`, `settings_auto_start_switch`,
  `settings_keep_screen_on_switch`, `settings_lockscreen_step_switch`, `settings_real_times_switch`,
  `settings_time_cues_switch`, `settings_reset_timing_button`, `settings_companion_switch`,
  `settings_checkin_<5|10|15|off>`, `settings_companion_sounds_switch`, `settings_detail_<fewer|regular|tinier>`,
  `settings_locked_<themes|timer_faces|celebrations>`
- S5: `settings_data_screen`, `settings_data_back_button`, `settings_export_json_button` / `_status`,
  `settings_export_markdown_button` / `_status`, `settings_import_button`, `settings_import_status`, `settings_storage`, `settings_numbers`,
  `settings_copy_summary_button`, `settings_summary_copied`, `settings_delete_all_button`,
  `settings_delete_confirm_1_button`, `settings_delete_confirm_2_button`, `settings_delete_cancel_button`
- S6: `about_screen`, `about_back_button`, `about_privacy`, `about_disclaimer`, `about_crisis_button`,
  `about_how_it_works_row`, `about_licences_row`, `about_feedback_row`, `about_rate_row`, `about_version`
- Licences: `licences_screen`, `licences_back_button`, `licences_list`, `licences_row_<i>`, `licences_text_<i>`

## Debug

Eval runner (debug builds only, still a placeholder): `eval_screen`, `eval_title`, `eval_back_button`.

## Widgets and quick capture (docs/plans/WIDGETS.md)

- S1: `settings_row_capture_tile` (Android 13+ only).
- Android widget views (RemoteViews ids, not test tags): `widget_root`, `widget_title`, `widget_progress`,
  `widget_step`, `widget_upcoming`, `widget_start`, `widget_done`.
