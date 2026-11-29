static void style_desktop(Panel *p) {
    const char *colors=p->dark?
        "@define-color surface #222326; @define-color card #303136; @define-color ink #f2f3f5; @define-color hover #41444b; @define-color accent #355678; @define-color divider #45474c; @define-color muted #a0a3ab; @define-color switch_on #477caf; @define-color focus_ring #82b9ee;":
        "@define-color surface #f2f3f6; @define-color card #ffffff; @define-color ink #20232a; @define-color hover #e4e7ec; @define-color accent #d6e8fc; @define-color divider #d6d8dd; @define-color muted #646973; @define-color switch_on #386c9c; @define-color focus_ring #366795;";
    const char *settings_colors=p->dark?
        "@define-color md_surface #111318; @define-color md_card #1e2025; @define-color md_ink #e2e2e9; @define-color md_muted #c4c6d0; @define-color md_outline #8e9099; @define-color md_primary #adc6ff; @define-color md_selected #30476a;":
        "@define-color md_surface #f9f9ff; @define-color md_card #ededf4; @define-color md_ink #191b20; @define-color md_muted #444751; @define-color md_outline #747780; @define-color md_primary #375e9d; @define-color md_selected #d7e3ff;";
    g_object_set(gtk_settings_get_default(),"gtk-application-prefer-dark-theme",p->dark,NULL);
    char *css=g_strdup_printf("%s %s * {font-family:'Source Han Sans CN','Noto Sans CJK SC',sans-serif;font-size:%dpx;}"
        ".xfce4-panel,#xdesx-bar,#xdesx-launcher,#xdesx-notifications,#xdesx-settings,menu,popover {background:@surface;color:@ink;}"
        "button,entry,menuitem {color:@ink;} #xdesx-launcher button,#xdesx-notifications button,#xdesx-settings button,popover button,#xdesx-bar button {background:@card;color:@ink;border:0;box-shadow:none;border-radius:6px;padding:4px %dpx;}"
        "#xdesx-bar button {background:transparent;padding:0 %dpx;min-height:0;}"
        "#xdesx-bar .task {background:@card;} #xdesx-bar .task.active,#xdesx-settings .chosen,#xdesx-launcher button:checked {background:@accent;}"
        "#xdesx-settings button:hover,#xdesx-launcher button:hover,#xdesx-notifications button:hover,#xdesx-bar button:hover,popover button:hover,menuitem:hover {background:@hover;}"
        "#xdesx-settings stacksidebar list {background:@surface;} #xdesx-settings stacksidebar row {color:@ink;padding:6px;border-radius:7px;margin:2px 6px;}"
        "#xdesx-settings stacksidebar row:selected {background:@accent;} #xdesx-settings stack {background:@surface;}"
        ".content-card {background:@card;color:@ink;border:1px solid @divider;border-radius:12px;padding:0.9em;} .card-title {font-weight:bold;} #xdesx-settings button,#xdesx-notifications button {background:@surface;border:1px solid @divider;min-height:1.8em;padding:0.28em 0.8em;} #xdesx-settings button.chosen {background:@accent;} .page-title {font-weight:bold;font-size:%dpx;}"
        "#xdesx-settings spinbutton,#xdesx-settings spinbutton entry,#xdesx-settings entry,#xdesx-settings combobox button {background:@surface;color:@ink;border:1px solid @divider;box-shadow:none;caret-color:@ink;}"
        "#xdesx-settings #ssh-key-scroll {background:@card;border:1px solid @divider;border-radius:6px;}"
        "#xdesx-settings #ssh-key-editor,#xdesx-settings #ssh-key-editor text {background:@card;color:@ink;caret-color:@ink;font-family:monospace;}"
        "#xdesx-settings #ssh-key-editor text selection {background:@accent;color:@ink;}"
        "#xdesx-settings spinbutton selection,#xdesx-settings entry selection,menu menuitem:hover,window.completion-popup treeview:selected {background:@accent;color:@ink;}"
        "#xdesx-settings switch {background:@divider;color:@ink;border:1px solid @muted;box-shadow:none;}"
        "#xdesx-settings switch:checked {background:@switch_on;border-color:@switch_on;color:white;}"
        "#xdesx-notifications .notify-group {background:@card;color:@ink;border:1px solid @divider;border-radius:12px;padding:0.45em;}"
        "#xdesx-notifications button.notify-heading,#xdesx-notifications button.notify-body {background:transparent;color:@ink;border:0;box-shadow:none;padding:0.4em;}"
        "#xdesx-notifications button.notify-heading:disabled,#xdesx-notifications button.notify-body:disabled {color:@ink;opacity:1;}"
        "#xdesx-notifications button.notify-body:hover,#xdesx-notifications button.notify-heading:hover {background:@hover;}"
        "#xdesx-notifications button:focus {outline:2px solid @focus_ring;outline-offset:-2px;}"
        "#xdesx-notifications .notify-time {color:@muted;font-size:0.87em;} #xdesx-notifications .notify-dot {color:@focus_ring;font-size:0.72em;}"
        "#xdesx-notifications .notify-avatar {background:@accent;color:@ink;border-radius:7px;min-width:1.7em;min-height:1.7em;}"
        "#xdesx-settings switch slider {background:@card;border:1px solid @muted;box-shadow:none;}"
        "#xdesx-settings switch:checked slider {background:white;border-color:white;}"
        "#xdesx-settings button:disabled,#xdesx-settings spinbutton:disabled,#xdesx-settings spinbutton:disabled entry,#xdesx-settings entry:disabled,#xdesx-settings switch:disabled {color:@muted;background:@card;border-color:@divider;}"
        "#xdesx-settings button:focus,#xdesx-settings entry:focus,#xdesx-settings switch:focus {border-color:@focus_ring;}"
        "#xdesx-settings .dialog-action-area,#xdesx-settings .dialog-action-box {background:@surface;color:@ink;}"
        "window.completion-popup,window.completion-popup treeview,menu menuitem {background:@surface;color:@ink;}"
        ".guide-heading {font-weight:bold;font-size:1.18em;margin-bottom:0.25em;} .guide-marker {font-weight:bold;color:@ink;background:@accent;border-radius:6px;min-width:1.55em;padding:0.1em;}"
        "#xdesx-settings button.add-device {background:@card;border:1px dashed @divider;border-radius:12px;} #xdesx-settings button.add-device:hover {background:@hover;} .add-symbol {font-size:2em;color:@ink;}"
        "#xdesx-launcher #xdesx-power {color:%s;font-weight:bold;} #xdesx-launcher entry {background:@card;color:@ink;}"
        "#category-content,#xdesx-launcher #category-tabs button:checked {background:@card;}"
        "#xdesx-launcher #category-tabs button {background:transparent;border-radius:6px 6px 0 0;}"
        "#xdesx-launcher button.app-tile {padding:%dpx;background:transparent;}"
        "#xdesx-launcher button.app-tile:hover,#xdesx-launcher button.app-tile:focus {background:@hover;}"
        "#xdesx-settings {background:@md_surface;color:@md_ink;}"
        "#xdesx-settings stacksidebar list,#xdesx-settings stack {background:@md_surface;}"
        "#xdesx-settings stacksidebar row {color:@md_muted;border-radius:1.4em;padding:0.55em 0.85em;margin:2px 4px;}"
        "#xdesx-settings stacksidebar row:selected {background:@md_selected;color:@md_ink;} "
        "#xdesx-settings .content-card {background:@md_card;color:@md_ink;border:0;border-radius:1.15em;padding:1em;}"
        "#xdesx-settings .card-title {font-weight:600;color:@md_ink;}"
        "#xdesx-settings .page-title {font-weight:600;color:@md_ink;}"
        "#xdesx-settings button,#xdesx-settings combobox button {background:@md_card;color:@md_primary;border:1px solid @md_outline;border-radius:1.3em;min-height:1.95em;padding:0.25em 0.85em;}"
        "#xdesx-settings entry {background:@md_surface;color:@md_ink;border:1px solid @md_outline;border-radius:0.65em;}"
        "#xdesx-settings button:hover,#xdesx-settings stacksidebar row:hover {background:mix(@md_card,@md_primary,0.10);}"
        "#xdesx-settings button:active {background:mix(@md_card,@md_primary,0.18);}"
        "#xdesx-settings button.chosen,#xdesx-settings button:checked {background:@md_selected;color:@md_ink;border-color:@md_primary;}"
        "#xdesx-settings button:focus,#xdesx-settings entry:focus,#xdesx-settings switch:focus {outline:2px solid @md_primary;outline-offset:-2px;}"
        "#xdesx-settings button:disabled,#xdesx-settings entry:disabled {background:@md_card;color:@md_muted;border-color:@md_outline;opacity:0.60;}"
        "menuitem {padding:5px 9px;}",colors,settings_colors,14*p->scale/100,8*p->scale/100,8*p->scale/100,22*p->scale/100,p->dark?"#ff827b":"#ba322e",7*p->scale/100);
    gtk_css_provider_load_from_data(p->css,css,-1,NULL);
    g_free(css);
}
