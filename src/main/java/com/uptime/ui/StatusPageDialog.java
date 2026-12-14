package com.uptime.ui;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.uptime.dto.MonitorResponse;
import com.uptime.dto.StatusPageRequest;
import com.uptime.dto.StatusPageResponse;
import com.uptime.service.ApiException;
import com.uptime.service.MonitorService;
import com.uptime.service.StatusPageService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.checkbox.CheckboxGroupVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;

/** Configura a página de status pública: endereço, título e quais monitores aparecem. */
final class StatusPageDialog extends Dialog {

    StatusPageDialog(UUID userId, MonitorService monitorService, StatusPageService statusPages) {
        setHeaderTitle("Página de status pública");
        setWidth("520px");

        StatusPageResponse current = statusPages.get(userId);
        List<MonitorResponse> all = monitorService.list(userId);

        VerticalLayout body = new VerticalLayout();
        body.setPadding(false);

        Paragraph hint = new Paragraph("Compartilhe o estado dos seus serviços com clientes, sem exigir login. "
                + "Só aparecem nome, estado e disponibilidade — nunca URLs nem detalhes dos erros.");
        hint.getStyle().set("color", "var(--lumo-secondary-text-color)").set("margin", "0");
        body.add(hint);

        TextField slug = new TextField("Endereço");
        slug.setPrefixComponent(new Span("/status/"));
        slug.setWidthFull();
        slug.setMaxLength(64);
        slug.setHelperText("3 a 64 caracteres: letras, números e hífen");
        slug.setValue(current.slug() == null ? "" : current.slug());

        TextField title = new TextField("Título (opcional)");
        title.setWidthFull();
        title.setMaxLength(120);
        title.setValue(current.title() == null ? "" : current.title());

        CheckboxGroup<MonitorResponse> shown = new CheckboxGroup<>();
        shown.setLabel("Monitores exibidos");
        shown.addThemeVariants(CheckboxGroupVariant.LUMO_VERTICAL);
        shown.setItems(all);
        shown.setItemLabelGenerator(MonitorResponse::name);
        Set<UUID> selected = Set.copyOf(current.monitorIds());
        shown.setValue(all.stream().filter(m -> selected.contains(m.id())).collect(Collectors.toSet()));

        body.add(slug, title);
        if (all.isEmpty()) {
            Span empty = new Span("Crie um monitor para poder publicá-lo.");
            empty.getStyle().set("color", "var(--lumo-secondary-text-color)");
            body.add(empty);
        } else {
            body.add(shown);
        }
        if (current.enabled()) {
            Anchor open = new Anchor(current.path(), "Abrir página pública");
            open.setTarget("_blank");
            body.add(open);
        }
        add(body);

        Button save = new Button("Salvar", e -> {
            try {
                statusPages.configure(userId, new StatusPageRequest(slug.getValue(), title.getValue(),
                        shown.getValue().stream().map(MonitorResponse::id).toList()));
                toast("Página de status salva", NotificationVariant.LUMO_SUCCESS);
                close();
            } catch (ApiException ex) {
                toast(ex.getMessage(), NotificationVariant.LUMO_ERROR);
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Button cancel = new Button("Cancelar", e -> close());

        getFooter().add(cancel);
        if (current.enabled()) {
            Button disable = new Button("Desativar", e -> {
                statusPages.disable(userId);
                toast("Página de status desativada", NotificationVariant.LUMO_SUCCESS);
                close();
            });
            disable.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
            getFooter().add(disable);
        }
        getFooter().add(save);
    }

    private static void toast(String message, NotificationVariant variant) {
        Notification.show(message, 4000, Notification.Position.TOP_END).addThemeVariants(variant);
    }
}
