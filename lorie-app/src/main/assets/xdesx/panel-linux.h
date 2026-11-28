/* The Ubuntu controls belong to their page; updates never rebuild the navigation. */
typedef struct {
    GtkWidget *region, *language, *zone, *region_hint, *save;
    GtkWidget *ssh, *enable, *network, *status, *keys, *retry;
    gchar *region_state, *ssh_state;
    gboolean updating, pending_region, ssh_enabled, ssh_lan;
} LinuxControls;

static void free_linux_controls(gpointer data) {
    LinuxControls *c=data;
    g_free(c->region_state);
    g_free(c->ssh_state);
    g_free(c);
}

static void linux_heading(GtkWidget *card,const char *title) {
    GtkWidget *heading=notification_label(title);
    gtk_style_context_add_class(gtk_widget_get_style_context(heading),"card-title");
    gtk_box_pack_start(GTK_BOX(card),heading,FALSE,FALSE,0);
}

static gboolean linux_confirm(GtkWidget *w,const char *title,const char *detail,const char *accept) {
    GtkWidget *dialog=gtk_message_dialog_new(GTK_WINDOW(gtk_widget_get_toplevel(w)),
        GTK_DIALOG_MODAL|GTK_DIALOG_DESTROY_WITH_PARENT,GTK_MESSAGE_QUESTION,GTK_BUTTONS_NONE,"%s",title);
    gtk_widget_set_name(dialog,"xdesx-settings");
    gtk_message_dialog_format_secondary_text(GTK_MESSAGE_DIALOG(dialog),"%s",detail);
    gtk_dialog_add_buttons(GTK_DIALOG(dialog),T("取消"),GTK_RESPONSE_CANCEL,accept,GTK_RESPONSE_ACCEPT,NULL);
    gtk_dialog_set_default_response(GTK_DIALOG(dialog),GTK_RESPONSE_CANCEL);
    gboolean confirmed=gtk_dialog_run(GTK_DIALOG(dialog))==GTK_RESPONSE_ACCEPT;
    gtk_widget_destroy(dialog);
    return confirmed;
}

static const char *locale_label(const char *id) {
    if(!g_ascii_strncasecmp(id,"en_US",5))return "English (US)";
    if(!g_ascii_strncasecmp(id,"de_DE",5))return "Deutsch";
    if(!g_ascii_strncasecmp(id,"zh_CN",5))return "简体中文";
    if(!g_ascii_strncasecmp(id,"zh_TW",5))return "繁體中文";
    return id;
}

static gboolean region_choice(LinuxControls *c,const char **language,const char **zone) {
    *language=gtk_combo_box_get_active_id(GTK_COMBO_BOX(c->language));
    const char *text=gtk_entry_get_text(GTK_ENTRY(gtk_bin_get_child(GTK_BIN(c->zone))));
    *zone=!strcmp(text,T("跟随手机时区"))?"system":text;
    if(!*language || !**zone || !c->region_state)return FALSE;
    g_auto(GStrv) lines=g_strsplit(c->region_state,"\n",-1);
    if(!lines[0] || !lines[1] || (!c->pending_region && !strcmp(lines[0],*language) && !strcmp(lines[1],*zone)))return FALSE;
    for(guint i=2;lines[i];i++)
        if(g_str_has_prefix(lines[i],"Z ") && !strcmp(lines[i]+2,*zone))return TRUE;
    return FALSE;
}

static void region_changed(GtkWidget *unused,LinuxControls *c) {
    if(c->updating)return;
    const char *language,*zone;
    gtk_widget_set_sensitive(c->save,region_choice(c,&language,&zone));
}

static void load_region(LinuxControls *c) {
    g_autofree gchar *state=NULL;
    if(!g_file_get_contents("run/ubuntu-region",&state,NULL,NULL) || !g_strcmp0(state,c->region_state))return;
    g_auto(GStrv) lines=g_strsplit(state,"\n",-1);
    if(!lines[0] || !lines[1])return;
    // A phone time-zone change can arrive while the user is editing. Keep their
    // selections if the saved choices are unchanged, including incomplete input.
    g_auto(GStrv) previous=c->region_state?g_strsplit(c->region_state,"\n",3):NULL;
    gboolean preserve=previous && previous[0] && previous[1] &&
                      !strcmp(previous[0],lines[0]) && !strcmp(previous[1],lines[1]);
    g_autofree gchar *draft_language=preserve?g_strdup(gtk_combo_box_get_active_id(GTK_COMBO_BOX(c->language))):NULL;
    GtkEntry *zone_entry=GTK_ENTRY(gtk_bin_get_child(GTK_BIN(c->zone)));
    g_autofree gchar *draft_zone=preserve?g_strdup(gtk_entry_get_text(zone_entry)):NULL;
    c->updating=TRUE;
    c->pending_region=FALSE;
    gtk_combo_box_text_remove_all(GTK_COMBO_BOX_TEXT(c->language));
    gtk_combo_box_text_remove_all(GTK_COMBO_BOX_TEXT(c->zone));
    for(guint i=2;lines[i];i++){
        const char *line=lines[i];
        if(!strcmp(line,"P 1")){
            c->pending_region=TRUE;
        }else if(g_str_has_prefix(line,"L ")){
            g_auto(GStrv) locale=g_strsplit(line+2,"\t",2);
            if(!strcmp(locale[0],"system")){
                gtk_combo_box_text_prepend(GTK_COMBO_BOX_TEXT(c->language),"system",T("跟随 xdesx 语言"));
            }else{
                g_autofree gchar *label=locale[1] && *locale[1]?g_strdup_printf("%s (%s)",locale[1],locale[0]):NULL;
                gtk_combo_box_text_append(GTK_COMBO_BOX_TEXT(c->language),locale[0],label?label:locale_label(locale[0]));
            }
        }else if(!strcmp(line,"Z system")){
            gtk_combo_box_text_prepend(GTK_COMBO_BOX_TEXT(c->zone),"system",T("跟随手机时区"));
        }else if(g_str_has_prefix(line,"Z ")){
            gtk_combo_box_text_append(GTK_COMBO_BOX_TEXT(c->zone),line+2,line+2);
        }
    }
    if(!draft_language || !gtk_combo_box_set_active_id(GTK_COMBO_BOX(c->language),draft_language))
        gtk_combo_box_set_active_id(GTK_COMBO_BOX(c->language),lines[0]);
    if(draft_zone)gtk_entry_set_text(zone_entry,draft_zone);
    else gtk_combo_box_set_active_id(GTK_COMBO_BOX(c->zone),lines[1]);
    gtk_label_set_text(GTK_LABEL(c->region_hint),c->pending_region?
        T("跟随设置已变化。下次启动 Ubuntu 时会生效，也可以现在保存并重启。"):
        T("跟随设置会在下次启动 Ubuntu 时更新，已打开的 Linux 应用会继续运行。"));
    g_free(c->region_state);
    c->region_state=g_steal_pointer(&state);
    c->updating=FALSE;
    region_changed(NULL,c);
}

static void save_region(GtkWidget *button,LinuxControls *c) {
    const char *language,*zone;
    if(!region_choice(c,&language,&zone))return;
    g_autofree gchar *values=g_strjoin("\n",language,zone,NULL);
    g_autofree gchar *encoded=g_base64_encode((const guchar*)values,strlen(values));
    if(strlen(encoded)>512)return;
    if(linux_confirm(button,T("保存并重启 Ubuntu？"),
            T("打开的 Linux 应用将关闭。请先保存工作。"),T("保存并重启"))) {
        g_autofree gchar *op=g_strconcat("linux-region-",encoded,NULL);
        action(op);
    }
}

static GtkWidget *region_field(GtkWidget *card,const char *name,GtkWidget *combo) {
    GtkWidget *label=notification_label(name);
    gtk_label_set_mnemonic_widget(GTK_LABEL(label),combo);
    gtk_box_pack_start(GTK_BOX(card),label,FALSE,FALSE,0);
    gtk_box_pack_start(GTK_BOX(card),combo,FALSE,FALSE,0);
    return combo;
}

static gboolean time_zone_matches(GtkEntryCompletion *completion,const gchar *key,GtkTreeIter *iter,gpointer unused) {
    g_autofree gchar *id=NULL;
    gtk_tree_model_get(gtk_entry_completion_get_model(completion),iter,0,&id,-1);
    g_autofree gchar *lower=g_ascii_strdown(id,-1);
    return strstr(lower,key)!=NULL;
}

static void region_card(GtkWidget *page,LinuxControls *c) {
    c->region=settings_card(page);
    linux_heading(c->region,T("语言与时区"));
    c->language=region_field(c->region,T("应用语言"),gtk_combo_box_text_new());
    GList *cells=gtk_cell_layout_get_cells(GTK_CELL_LAYOUT(c->language));
    for(GList *it=cells;it;it=it->next)
        if(GTK_IS_CELL_RENDERER_TEXT(it->data))g_object_set(it->data,"ellipsize",PANGO_ELLIPSIZE_END,"max-width-chars",34,NULL);
    g_list_free(cells);
    c->zone=region_field(c->region,T("时区"),gtk_combo_box_text_new_with_entry());
    GtkWidget *entry=gtk_bin_get_child(GTK_BIN(c->zone));
    gtk_entry_set_placeholder_text(GTK_ENTRY(entry),T("输入或选择时区"));
    GtkEntryCompletion *matches=gtk_entry_completion_new();
    gtk_entry_completion_set_model(matches,gtk_combo_box_get_model(GTK_COMBO_BOX(c->zone)));
    gtk_entry_completion_set_text_column(matches,0);
    gtk_entry_completion_set_match_func(matches,time_zone_matches,NULL,NULL);
    gtk_entry_set_completion(GTK_ENTRY(entry),matches);
    g_object_unref(matches);
    c->region_hint=notification_label("");
    gtk_box_pack_start(GTK_BOX(c->region),c->region_hint,FALSE,FALSE,0);
    c->save=gtk_button_new_with_label(T("保存并重启"));
    gtk_widget_set_sensitive(c->save,FALSE);
    gtk_widget_set_halign(c->save,GTK_ALIGN_START);
    gtk_box_pack_start(GTK_BOX(c->region),c->save,FALSE,FALSE,0);
    g_signal_connect(c->language,"changed",G_CALLBACK(region_changed),c);
    g_signal_connect(entry,"changed",G_CALLBACK(region_changed),c);
    g_signal_connect(c->save,"clicked",G_CALLBACK(save_region),c);
    load_region(c);
}

static void remove_public_key(GtkWidget *button,gpointer unused) {
    const char *key=g_object_get_data(G_OBJECT(button),"public-key");
    g_autofree gchar *encoded=g_base64_encode((const guchar*)key,strlen(key));
    g_autofree gchar *op=g_strconcat("linux-ssh-del-",encoded,NULL);
    if(linux_confirm(button,T("移除此公钥？"),T("这把密钥将无法用于新的 SSH 登录。"),T("移除")))action(op);
}

static void public_key_row(GtkWidget *list,const char *key) {
    g_auto(GStrv) parts=g_strsplit(key," ",3);
    if(!parts[0] || !parts[1])return;
    gsize n=0;
    g_autofree guchar *raw=g_base64_decode(parts[1],&n);
    GChecksum *sum=g_checksum_new(G_CHECKSUM_SHA256);
    g_checksum_update(sum,raw,n);
    guchar digest[32];gsize size=sizeof(digest);
    g_checksum_get_digest(sum,digest,&size);
    g_checksum_free(sum);
    g_autofree gchar *fingerprint=g_base64_encode(digest,size);
    fingerprint[strcspn(fingerprint,"=")]='\0';
    g_autofree gchar *title=g_strdup_printf("%s · SHA256:%.12s…",parts[2] && *parts[2]?parts[2]:parts[0],fingerprint);
    GtkWidget *row=gtk_box_new(GTK_ORIENTATION_HORIZONTAL,8);
    GtkWidget *text=notification_label(title);
    gtk_label_set_line_wrap(GTK_LABEL(text),FALSE);
    gtk_label_set_ellipsize(GTK_LABEL(text),PANGO_ELLIPSIZE_END);
    gtk_widget_set_tooltip_text(text,fingerprint);
    gtk_box_pack_start(GTK_BOX(row),text,TRUE,TRUE,0);
    GtkWidget *remove=gtk_button_new_with_label(T("移除"));
    g_object_set_data_full(G_OBJECT(remove),"public-key",g_strdup(key),g_free);
    g_signal_connect(remove,"clicked",G_CALLBACK(remove_public_key),NULL);
    gtk_box_pack_end(GTK_BOX(row),remove,FALSE,FALSE,0);
    gtk_box_pack_start(GTK_BOX(list),row,FALSE,FALSE,0);
}

static void add_public_key(GtkWidget *button,gpointer unused) {
    GtkWidget *dialog=gtk_dialog_new_with_buttons(T("添加 SSH 公钥"),GTK_WINDOW(gtk_widget_get_toplevel(button)),
        GTK_DIALOG_MODAL|GTK_DIALOG_DESTROY_WITH_PARENT,T("取消"),GTK_RESPONSE_CANCEL,T("添加"),GTK_RESPONSE_ACCEPT,NULL);
    gtk_widget_set_name(dialog,"xdesx-settings");
    GtkWidget *content=gtk_dialog_get_content_area(GTK_DIALOG(dialog));
    gtk_container_set_border_width(GTK_CONTAINER(content),12);
    GtkWidget *entry=gtk_entry_new(), *hint=notification_label(T("从另一台设备复制一行 OpenSSH 公钥。"));
    gtk_entry_set_placeholder_text(GTK_ENTRY(entry),"ssh-ed25519 AAAA…");
    gtk_entry_set_width_chars(GTK_ENTRY(entry),36);
    gtk_container_add(GTK_CONTAINER(content),entry);
    gtk_container_add(GTK_CONTAINER(content),hint);
    gtk_widget_show_all(content);
    while(gtk_dialog_run(GTK_DIALOG(dialog))==GTK_RESPONSE_ACCEPT){
        g_autofree gchar *key=g_strdup(gtk_entry_get_text(GTK_ENTRY(entry)));
        g_strstrip(key);
        if(strlen(key)>6144 || !g_regex_match_simple("^(ssh-(ed25519|rsa)|ecdsa-sha2-nistp(256|384|521)|sk-(ssh-ed25519|ecdsa-sha2-nistp256)@openssh\\.com) [A-Za-z0-9+/=]{20,}( [^\\r\\n]*)?\\z",key,0,0)){
            gtk_label_set_text(GTK_LABEL(hint),T("请输入有效的单行 OpenSSH 公钥（最多 6144 字节）。"));
            continue;
        }
        g_autofree gchar *encoded=g_base64_encode((const guchar*)key,strlen(key));
        g_autofree gchar *op=g_strconcat("linux-ssh-add-",encoded,NULL);
        if(action(op))break;
        gtk_label_set_text(GTK_LABEL(hint),T("无法连接到桌面服务。"));
    }
    gtk_widget_destroy(dialog);
}

/* The service owns both switches. A click sends a request; the next snapshot
 * supplies its resulting state, including a failed or cancelled start. */
static gboolean ssh_toggled(GtkSwitch *widget,gboolean on,LinuxControls *c) {
    if(c->updating)return FALSE;
    gboolean lan=GTK_WIDGET(widget)==c->network;
    gboolean previous=lan?c->ssh_lan:c->ssh_enabled;
    if(on==previous)return FALSE;
    c->updating=TRUE;
    gtk_switch_set_active(widget,previous);
    c->updating=FALSE;
    if(c->ssh_enabled && (lan || !on) &&
       !linux_confirm(GTK_WIDGET(widget),T("更改 SSH 连接设置？"),T("当前 SSH 连接可能会断开。"),T("继续")))return TRUE;
    action(lan?(on?"linux-ssh-lan-on":"linux-ssh-lan-off"):(on?"linux-ssh-on":"linux-ssh-off"));
    return TRUE;
}

static GtkWidget *ssh_switch(GtkWidget *card,const char *name,LinuxControls *c) {
    GtkWidget *row=gtk_box_new(GTK_ORIENTATION_HORIZONTAL,12);
    gtk_box_pack_start(GTK_BOX(row),notification_label(name),TRUE,TRUE,0);
    GtkWidget *toggle=gtk_switch_new();
    gtk_widget_set_valign(toggle,GTK_ALIGN_CENTER);
    atk_object_set_name(gtk_widget_get_accessible(toggle),name);
    gtk_box_pack_end(GTK_BOX(row),toggle,FALSE,FALSE,0);
    gtk_box_pack_start(GTK_BOX(card),row,FALSE,FALSE,0);
    g_signal_connect(toggle,"state-set",G_CALLBACK(ssh_toggled),c);
    return toggle;
}

static void load_ssh(LinuxControls *c) {
    g_autofree gchar *state=NULL;
    if(!g_file_get_contents("run/ubuntu-ssh",&state,NULL,NULL) || !g_strcmp0(state,c->ssh_state))return;
    g_auto(GStrv) lines=g_strsplit(state,"\n",-1);
    int enabled,lan,phase,running,port;
    if(!lines[0] || sscanf(lines[0],"%d\t%d\t%d\t%d\t%d",&enabled,&lan,&phase,&running,&port)!=5)return;
    GList *old=gtk_container_get_children(GTK_CONTAINER(c->keys));
    for(GList *it=old;it;it=it->next)gtk_widget_destroy(it->data);
    g_list_free(old);
    guint key_count=0;
    GString *status=g_string_new(phase==1?T("正在启动 SSH…"):phase==2?T("正在停止 SSH…"):
        running?T("SSH 正在运行"):enabled?T("SSH 未启动"):T("SSH 已关闭"));
    for(guint i=1;lines[i];i++){
        if(g_str_has_prefix(lines[i],"K ")){
            public_key_row(c->keys,lines[i]+2);
            key_count++;
        }else if(running && g_str_has_prefix(lines[i],"A ")){
            g_string_append_printf(status,"\nssh -p %d root@%s",port,lines[i]+2);
        }
    }
    if(!key_count)g_string_append_printf(status,"\n%s",T("先添加用于登录的 SSH 公钥。"));
    gtk_label_set_text(GTK_LABEL(c->status),status->str);
    g_string_free(status,TRUE);
    gtk_widget_show_all(c->keys);
    c->updating=TRUE;
    c->ssh_enabled=enabled;
    c->ssh_lan=lan;
    gtk_switch_set_active(GTK_SWITCH(c->enable),enabled);
    gtk_switch_set_state(GTK_SWITCH(c->enable),enabled);
    gtk_switch_set_active(GTK_SWITCH(c->network),lan);
    gtk_switch_set_state(GTK_SWITCH(c->network),lan);
    c->updating=FALSE;
    gtk_widget_set_sensitive(c->enable,!phase && (enabled || key_count));
    gtk_widget_set_sensitive(c->network,!phase);
    gtk_widget_set_visible(c->retry,enabled && !running && !phase && key_count);
    g_free(c->ssh_state);
    c->ssh_state=g_steal_pointer(&state);
}

static void ssh_card(GtkWidget *page,LinuxControls *c) {
    c->ssh=settings_card(page);
    linux_heading(c->ssh,T("远程登录 (SSH)"));
    c->enable=ssh_switch(c->ssh,T("启用 SSH"),c);
    c->network=ssh_switch(c->ssh,T("允许从局域网或 VPN 连接"),c);
    gtk_widget_set_sensitive(c->enable,FALSE);
    gtk_widget_set_sensitive(c->network,FALSE);
    gtk_box_pack_start(GTK_BOX(c->ssh),notification_label(T("默认仅限本机连接。允许网络访问后，其他设备可使用公钥登录 Ubuntu 的 root 账户。")),FALSE,FALSE,0);
    c->status=notification_label("");
    gtk_label_set_selectable(GTK_LABEL(c->status),TRUE);
    gtk_box_pack_start(GTK_BOX(c->ssh),c->status,FALSE,FALSE,0);
    c->keys=gtk_box_new(GTK_ORIENTATION_VERTICAL,6);
    gtk_box_pack_start(GTK_BOX(c->ssh),c->keys,FALSE,FALSE,0);
    GtkWidget *add=gtk_button_new_with_label(T("添加 SSH 公钥"));
    g_signal_connect(add,"clicked",G_CALLBACK(add_public_key),NULL);
    gtk_widget_set_halign(add,GTK_ALIGN_START);
    gtk_box_pack_start(GTK_BOX(c->ssh),add,FALSE,FALSE,0);
    c->retry=gtk_button_new_with_label(T("重试连接服务"));
    g_object_set_data(G_OBJECT(c->retry),"action","linux-ssh-retry");
    g_signal_connect(c->retry,"clicked",G_CALLBACK(selected),NULL);
    gtk_widget_set_no_show_all(c->retry,TRUE);
    gtk_widget_set_halign(c->retry,GTK_ALIGN_START);
    gtk_box_pack_start(GTK_BOX(c->ssh),c->retry,FALSE,FALSE,0);
    load_ssh(c);
}

static LinuxControls *linux_controls(Panel *p) {
    return g_object_get_data(G_OBJECT(p->stack),"linux-controls");
}

static void linux_page_selected(GtkStack *stack,GParamSpec *prop,gpointer unused) {
    if(!g_strcmp0(gtk_stack_get_visible_child_name(stack),"linux"))action("linux-status");
}
