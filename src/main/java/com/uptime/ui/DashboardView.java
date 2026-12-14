package com.uptime.ui;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.uptime.domain.AppUser;
import com.uptime.dto.HistoryBucket;
import com.uptime.dto.IncidentResponse;
import com.uptime.dto.MonitorHistory;
import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorUpdateRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.dto.PingLogResponse;
import com.uptime.dto.UptimeResponse;
import com.uptime.service.ApiException;
import com.uptime.service.MonitorEvents;
import com.uptime.service.MonitorService;
import com.uptime.service.StatusPageService;
import com.uptime.service.UserService;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.spring.security.AuthenticationContext;
import com.vaadin.flow.theme.lumo.Lumo;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import jakarta.annotation.security.PermitAll;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/** Painel principal: resumo, cadastro de monitores, lista com gráficos e incidentes em tempo real. */
@Route("")
@PageTitle("Uptime")
@PermitAll
public class DashboardView extends VerticalLayout {

    /** Pontos do sparkline por monitor (o gráfico tem ~112px; centenas de pontos só custam consultas). */
    private static final int SPARK_POINTS = 60;
    /** Atualizações por eventos de checagem são agrupadas nesta janela (evita refazer a tela a cada ping). */
    private static final long REFRESH_COALESCE_MS = 2_000;

    private static final String MUTED = "var(--lumo-secondary-text-color)";

    private final MonitorService monitorService;
    private final MonitorEvents events;
    private final StatusPageService statusPages;
    private final Validator validator;
    private final AppUser user;

    // fuso do navegador (detectado ao anexar); até lá, o do servidor
    private DateTimeFormatter dateTime = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());
    private DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    private final Set<UUID> expanded = new HashSet<>();
    private final AtomicBoolean refreshQueued = new AtomicBoolean(false);

    private final Div strip = card();
    private final Div formCard = card();
    private final Div listCard = card();

    private final TextField nameField = new TextField("Nome");
    private final TextField urlField = new TextField("URL");
    private final IntegerField intervalField = new IntegerField("Intervalo (s)");
    private final IntegerField thresholdField = new IntegerField("Falhas até declarar offline");
    private final IntegerField timeoutField = new IntegerField("Timeout (s)");
    private final IntegerField statusField = new IntegerField("Status HTTP esperado");
    private final TextField webhookField = new TextField("Webhook (Slack/Discord)");
    private final EmailField emailField = new EmailField("E-mail para alertas");

    private Button newMonitorButton;
    private Runnable unsubscribe = () -> { };
    private Registration pollRegistration;

    public DashboardView(AuthenticationContext authContext, UserService userService,
                         MonitorService monitorService, MonitorEvents events, Validator validator,
                         StatusPageService statusPages) {
        this.monitorService = monitorService;
        this.events = events;
        this.statusPages = statusPages;
        this.validator = validator;
        this.user = authContext.getPrincipalName()
                .flatMap(userService::findByEmail)
                .orElseThrow(() -> new IllegalStateException("Usuário autenticado não encontrado"));

        setWidthFull();
        setMaxWidth("960px");
        getStyle().set("margin", "0 auto");
        setPadding(true);
        setSpacing(true);

        buildForm();
        add(buildHeader(authContext), strip, formCard, listCard);
    }

    // ------------------------------------------------------------------ layout

    private Component buildHeader(AuthenticationContext authContext) {
        HorizontalLayout header = new HorizontalLayout();
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);

        Span brandName = new Span("Uptime");
        brandName.getStyle().set("font-size", "var(--lumo-font-size-xl)").set("font-weight", "600");
        HorizontalLayout brand = new HorizontalLayout(new Html("<div>" + SvgCharts.pulseMark(28) + "</div>"), brandName);
        brand.setAlignItems(FlexComponent.Alignment.CENTER);

        newMonitorButton = new Button("Novo monitor", new Icon(VaadinIcon.PLUS));
        newMonitorButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        newMonitorButton.addClickListener(e -> showForm(!formCard.isVisible()));

        Button statusPage = new Button("Página de status", new Icon(VaadinIcon.GLOBE));
        statusPage.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        statusPage.addClickListener(e -> new StatusPageDialog(user.getId(), monitorService, statusPages).open());

        Button logout = new Button("Sair", new Icon(VaadinIcon.SIGN_OUT));
        logout.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        logout.addClickListener(e -> authContext.logout());

        Button theme = new Button(new Icon(VaadinIcon.ADJUST));
        theme.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL);
        theme.setAriaLabel("Alternar tema claro/escuro");
        theme.addClickListener(e -> {
            var themes = UI.getCurrent().getElement().getThemeList();
            if (themes.contains(Lumo.DARK)) {
                themes.remove(Lumo.DARK);
            } else {
                themes.add(Lumo.DARK);
            }
        });

        header.add(brand, new HorizontalLayout(newMonitorButton, statusPage, logout, theme));
        return header;
    }

    private void showForm(boolean show) {
        formCard.setVisible(show);
        newMonitorButton.setText(show ? "Fechar" : "Novo monitor");
        newMonitorButton.setIcon(new Icon(show ? VaadinIcon.CLOSE_SMALL : VaadinIcon.PLUS));
    }

    private void buildForm() {
        nameField.setPlaceholder("api-principal");
        nameField.setRequiredIndicatorVisible(true);
        urlField.setPlaceholder("https://api.exemplo.com/health");
        urlField.setRequiredIndicatorVisible(true);
        intervalField.setValue(60);
        intervalField.setMin(30);
        intervalField.setMax(3600);
        intervalField.setStepButtonsVisible(true);
        intervalField.setHelperText("Cada monitor pode ter seu próprio intervalo (mín. 30s).");
        thresholdField.setValue(2);
        thresholdField.setMin(1);
        thresholdField.setMax(10);
        thresholdField.setStepButtonsVisible(true);
        thresholdField.setHelperText("Evita falso positivo por uma falha isolada (flapping).");
        timeoutField.setValue(5);
        timeoutField.setMin(1);
        timeoutField.setMax(60);
        timeoutField.setStepButtonsVisible(true);
        statusField.setValue(200);
        statusField.setMin(100);
        statusField.setMax(599);
        webhookField.setPlaceholder("https://hooks.slack.com/...");
        emailField.setPlaceholder("time@empresa.com");

        FormLayout advancedForm = new FormLayout(thresholdField, timeoutField, statusField, webhookField, emailField);
        advancedForm.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1),
                new FormLayout.ResponsiveStep("600px", 3));
        Details advanced = new Details("Opções avançadas (sensibilidade e notificações)", advancedForm);

        Button create = new Button("Criar monitor");
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        create.addClickListener(e -> createMonitor());

        FormLayout form = new FormLayout();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("600px", 3));
        form.add(nameField, urlField, intervalField);
        form.setColspan(nameField, 1);
        form.add(advanced, 3);
        form.add(create, 3);

        formCard.add(form);
        formCard.setVisible(false);
    }

    // ------------------------------------------------------------------ ações

    private void createMonitor() {
        MonitorRequest request = new MonitorRequest(
                nameField.getValue().trim(),
                urlField.getValue().trim(),
                intervalField.getValue(),
                timeoutField.getValue(),
                statusField.getValue(),
                null,
                thresholdField.getValue(),
                blankToNull(webhookField.getValue()),
                blankToNull(emailField.getValue()));

        Set<ConstraintViolation<MonitorRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            toast(violations.iterator().next().getMessage(), NotificationVariant.LUMO_ERROR);
            return;
        }
        try {
            monitorService.create(user.getId(), request);
        } catch (ApiException e) {
            toast(e.getMessage(), NotificationVariant.LUMO_ERROR);
            return;
        }
        toast("Monitor criado com sucesso!", NotificationVariant.LUMO_SUCCESS);
        nameField.clear();
        urlField.clear();
        webhookField.clear();
        emailField.clear();
        intervalField.setValue(60);
        thresholdField.setValue(2);
        timeoutField.setValue(5);
        statusField.setValue(200);
        showForm(false);
        refresh();
    }

    private void toggleActive(MonitorResponse m) {
        try {
            monitorService.update(user.getId(), m.id(),
                    new MonitorUpdateRequest(null, null, null, null, null, !m.isActive(), null, null, null));
            toast(m.isActive() ? "Monitor pausado" : "Monitor retomado", NotificationVariant.LUMO_SUCCESS);
        } catch (ApiException e) {
            toast(e.getMessage(), NotificationVariant.LUMO_ERROR);
        }
        refresh();
    }

    private void checkNow(MonitorResponse m) {
        try {
            monitorService.checkNow(user.getId(), m.id());
            toast("Verificação agendada: o resultado aparece em instantes", NotificationVariant.LUMO_SUCCESS);
        } catch (ApiException e) {
            toast(e.getMessage(), NotificationVariant.LUMO_ERROR);
        }
    }

    private static IntegerField intField(String label, int value, int min, int max) {
        IntegerField f = new IntegerField(label);
        f.setMin(min);
        f.setMax(max);
        f.setStepButtonsVisible(true);
        f.setValue(value);
        return f;
    }

    private void openEditDialog(MonitorResponse m) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Editar monitor");
        dialog.setWidth("560px");
        dialog.setMaxWidth("95vw");

        TextField name = new TextField("Nome");
        name.setValue(m.name());
        TextField url = new TextField("URL");
        url.setValue(m.url());
        IntegerField interval = intField("Intervalo (s)", m.intervalSeconds(), 30, 3600);
        IntegerField timeout = intField("Timeout (s)", m.timeoutSeconds(), 1, 60);
        IntegerField status = intField("Status HTTP esperado", m.expectedStatusCode(), 100, 599);
        IntegerField threshold = intField("Falhas até declarar offline", m.failureThreshold(), 1, 10);
        TextField webhook = new TextField("Webhook (Slack/Discord)");
        webhook.setValue(m.notifyWebhookUrl() == null ? "" : m.notifyWebhookUrl());
        EmailField email = new EmailField("E-mail para alertas");
        email.setValue(m.notifyEmail() == null ? "" : m.notifyEmail());

        FormLayout form = new FormLayout(name, url, interval, timeout, status, threshold, webhook, email);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("480px", 2));
        form.setColspan(name, 2);
        form.setColspan(url, 2);
        form.setColspan(webhook, 2);
        form.setColspan(email, 2);

        Button save = new Button("Salvar", e -> {
            // string vazia em webhook/e-mail remove o valor (semântica do PATCH)
            MonitorUpdateRequest request = new MonitorUpdateRequest(name.getValue().trim(), url.getValue().trim(),
                    interval.getValue(), timeout.getValue(), status.getValue(), null, threshold.getValue(),
                    webhook.getValue().trim(), email.getValue().trim());
            Set<ConstraintViolation<MonitorUpdateRequest>> violations = validator.validate(request);
            if (!violations.isEmpty()) {
                toast(violations.iterator().next().getMessage(), NotificationVariant.LUMO_ERROR);
                return;
            }
            try {
                monitorService.update(user.getId(), m.id(), request);
            } catch (ApiException ex) {
                toast(ex.getMessage(), NotificationVariant.LUMO_ERROR);
                return;
            }
            dialog.close();
            toast("Monitor atualizado", NotificationVariant.LUMO_SUCCESS);
            refresh();
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button("Cancelar", e -> dialog.close());

        dialog.add(form);
        dialog.getFooter().add(cancel, save);
        dialog.open();
    }

    private void deleteMonitor(MonitorResponse m) {
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader("Remover monitor");
        dialog.setText("Tem certeza que deseja remover \"" + m.name() + "\"? O histórico e os incidentes também serão apagados.");
        dialog.setCancelable(true);
        dialog.setCancelText("Cancelar");
        dialog.setConfirmText("Remover");
        dialog.setConfirmButtonTheme("error primary");
        dialog.addConfirmListener(e -> {
            try {
                monitorService.delete(user.getId(), m.id());
                expanded.remove(m.id());
                toast("Monitor removido", NotificationVariant.LUMO_SUCCESS);
            } catch (ApiException ex) {
                toast(ex.getMessage(), NotificationVariant.LUMO_ERROR);
            }
            refresh();
        });
        dialog.open();
    }

    // ------------------------------------------------------------------ atualização

    private void refresh() {
        List<MonitorResponse> monitors = monitorService.list(user.getId());
        updateStrip(monitors);

        listCard.removeAll();
        if (monitors.isEmpty()) {
            listCard.add(emptyState());
            return;
        }
        // uma única consulta agregada para todos os monitores (antes eram 3 por monitor)
        Map<UUID, UptimeResponse> summaries = monitorService.uptimeByMonitor(user.getId(), 7);
        for (MonitorResponse m : monitors) {
            listCard.add(buildRow(m, summaries.get(m.id())));
        }
    }

    private void updateStrip(List<MonitorResponse> monitors) {
        long total = monitors.size();
        long down = monitors.stream().filter(m -> "down".equals(m.status())).count();
        long up = monitors.stream().filter(m -> "up".equals(m.status())).count();
        long paused = monitors.stream().filter(m -> "paused".equals(m.status())).count();
        boolean allOk = down == 0 && total > 0;

        String headline = total == 0 ? "Sem monitores ainda"
                : allOk ? "Tudo operacional"
                : down + (down == 1 ? " interrupção detectada" : " interrupções detectadas");
        String color = total == 0 ? "var(--lumo-contrast-50pct)" : allOk ? SvgCharts.UP : SvgCharts.DOWN;

        H2 title = new H2(headline);
        title.getStyle().set("margin", "0");
        Span subtitle = new Span("Verificações contínuas dos seus endpoints");
        subtitle.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-s)");
        Div left = new Div(title, subtitle);

        HorizontalLayout stats = new HorizontalLayout(
                stat("Online", up, SvgCharts.UP),
                stat("Fora do ar", down, down > 0 ? SvgCharts.DOWN : "inherit"));
        if (paused > 0) {
            stats.add(stat("Pausados", paused, "inherit"));
        }
        stats.add(stat("Total", total, "inherit"));
        stats.setSpacing(true);

        HorizontalLayout content = new HorizontalLayout(left, stats);
        content.setWidthFull();
        content.setAlignItems(FlexComponent.Alignment.CENTER);
        content.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        content.getStyle().set("position", "relative").set("flex-wrap", "wrap");

        strip.removeAll();
        strip.getStyle().set("position", "relative").set("overflow", "hidden");
        strip.add(new Html("<div>" + SvgCharts.wave(color) + "</div>"), content);
    }

    private static Component stat(String label, long value, String color) {
        Span number = new Span(String.valueOf(value));
        number.getStyle().set("font-size", "var(--lumo-font-size-xxl)").set("font-weight", "500")
                .set("color", color).set("display", "block").set("text-align", "right");
        Span caption = new Span(label);
        caption.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)")
                .set("display", "block").set("text-align", "right");
        return new Div(number, caption);
    }

    private Component emptyState() {
        Span text = new Span("Nenhum monitor ainda. Adicione um endpoint para começar a receber pulsos.");
        text.getStyle().set("color", MUTED);
        Button add = new Button("Novo monitor", new Icon(VaadinIcon.PLUS));
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        add.addClickListener(e -> showForm(true));
        VerticalLayout box = new VerticalLayout(new Html("<div style='opacity:.6'>" + SvgCharts.pulseMark(32) + "</div>"),
                text, add);
        box.setAlignItems(FlexComponent.Alignment.CENTER);
        return box;
    }

    // ------------------------------------------------------------------ linha de monitor

    private Component buildRow(MonitorResponse m, UptimeResponse summary) {
        UUID userId = user.getId();
        UptimeResponse uptime = summary != null ? summary
                : new UptimeResponse(m.id().toString(), 7, 0, 0, 0.0, 0.0);
        List<PingLogResponse> logs = monitorService.logs(userId, m.id(), 24, SPARK_POINTS);
        List<Double> latencies = new ArrayList<>();
        for (int i = logs.size() - 1; i >= 0; i--) { // logs vêm do mais recente para o mais antigo
            latencies.add(logs.get(i).responseTimeMs());
        }
        boolean open = expanded.contains(m.id());
        String status = m.status();

        Span dot = new Span();
        dot.getStyle().set("width", "10px").set("height", "10px").set("border-radius", "50%")
                .set("flex-shrink", "0").set("display", "inline-block").set("background", statusColor(status));
        dot.getElement().setAttribute("title", statusLabel(status));
        dot.getElement().setAttribute("role", "img");
        dot.getElement().setAttribute("aria-label", statusLabel(status));

        Span name = new Span(m.name());
        name.getStyle().set("font-weight", "500");
        Div title = new Div(name);
        if (m.consecutiveFailures() > 0 && !"down".equals(status)) {
            Span warn = new Span(" (" + m.consecutiveFailures() + "/" + m.failureThreshold() + " falhas)");
            warn.getStyle().set("color", SvgCharts.WARN).set("font-size", "var(--lumo-font-size-xs)");
            title.add(warn);
        }
        Span url = new Span(m.url());
        url.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)").set("display", "block")
                .set("overflow", "hidden").set("text-overflow", "ellipsis").set("white-space", "nowrap");
        Div info = new Div(title, url);
        info.getStyle().set("flex", "1").set("min-width", "0");

        Span badge = new Span(statusLabel(status));
        badge.getElement().getThemeList().add("badge " + badgeVariant(status));

        Html spark = new Html("<div style='flex-shrink:0'>"
                + SvgCharts.sparkline(latencies, "down".equals(status) ? SvgCharts.DOWN : SvgCharts.UP) + "</div>");

        Span interval = metric(m.intervalSeconds() + "s", "56px", "Intervalo entre checagens");
        Span latency = metric(uptime.totalChecks() > 0 ? Math.round(uptime.avgLatencyMs()) + "ms" : "—", "64px",
                "Latência média (últimos 7 dias)");
        Span pct = metric(uptime.totalChecks() > 0 ? String.format("%.1f%%", uptime.uptimePercent()) : "—", "64px",
                "Disponibilidade (últimos 7 dias)");

        Button expand = new Button(new Icon(open ? VaadinIcon.ANGLE_UP : VaadinIcon.ANGLE_DOWN));
        expand.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        expand.setAriaLabel(open ? "Recolher detalhes" : "Expandir detalhes");
        expand.addClickListener(e -> {
            if (!expanded.remove(m.id())) {
                expanded.add(m.id());
            }
            refresh();
        });

        Button check = new Button(new Icon(VaadinIcon.REFRESH));
        check.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        check.setAriaLabel("Verificar " + m.name() + " agora");
        check.getElement().setAttribute("title", "Verificar agora");
        check.setEnabled(m.isActive());
        check.addClickListener(e -> checkNow(m));

        Button pause = new Button(new Icon(m.isActive() ? VaadinIcon.PAUSE : VaadinIcon.PLAY));
        pause.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        pause.setAriaLabel((m.isActive() ? "Pausar " : "Retomar ") + m.name());
        pause.getElement().setAttribute("title", m.isActive() ? "Pausar monitoramento" : "Retomar monitoramento");
        pause.addClickListener(e -> toggleActive(m));

        Button edit = new Button(new Icon(VaadinIcon.EDIT));
        edit.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        edit.setAriaLabel("Editar " + m.name());
        edit.getElement().setAttribute("title", "Editar");
        edit.addClickListener(e -> openEditDialog(m));

        Button delete = new Button(new Icon(VaadinIcon.TRASH));
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_ERROR);
        delete.setAriaLabel("Remover " + m.name());
        delete.addClickListener(e -> deleteMonitor(m));

        HorizontalLayout line = new HorizontalLayout(dot, info, badge, spark, interval, latency, pct, expand, check, pause, edit, delete);
        line.setWidthFull();
        line.setAlignItems(FlexComponent.Alignment.CENTER);
        line.getStyle().set("flex-wrap", "wrap");

        Div row = new Div(line);
        row.getStyle().set("border-bottom", "1px solid var(--lumo-contrast-10pct)").set("padding", "var(--lumo-space-xs) 0");
        if (open) {
            row.add(buildDetails(m));
        }
        return row;
    }

    private Component buildDetails(MonitorResponse m) {
        UUID userId = user.getId();
        MonitorHistory history = monitorService.history(userId, m.id(), 24, 60);
        List<IncidentResponse> incidents = monitorService.incidents(userId, m.id(), 5);

        Div details = new Div();
        details.getStyle().set("border-top", "1px dashed var(--lumo-contrast-20pct)")
                .set("padding", "var(--lumo-space-m) var(--lumo-space-xs)");

        if (history.buckets().isEmpty()) {
            Span none = new Span("Ainda não há checagens suficientes neste período para gerar o gráfico.");
            none.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)");
            details.add(none);
        } else {
            Div charts = new Div(uptimeChart(history), latencyChart(history));
            charts.getStyle().set("display", "grid")
                    .set("grid-template-columns", "repeat(auto-fit, minmax(260px, 1fr))").set("gap", "var(--lumo-space-m)");
            details.add(charts);
        }

        Span incidentsTitle = new Span("Últimos incidentes");
        incidentsTitle.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)")
                .set("font-weight", "500").set("display", "block").set("margin-top", "var(--lumo-space-m)");
        details.add(incidentsTitle);

        if (incidents.isEmpty()) {
            Span none = new Span("Nenhum incidente registrado.");
            none.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)");
            details.add(none);
        } else {
            for (IncidentResponse inc : incidents) {
                String period = dateTime.format(inc.startedAt())
                        + (inc.resolvedAt() != null
                            ? " → " + dateTime.format(inc.resolvedAt()) + " (" + humanDuration(inc.startedAt(), inc.resolvedAt()) + ")"
                            : " → em aberto (" + humanDuration(inc.startedAt(), Instant.now()) + ")");
                Span when = new Span(period);
                Span cause = new Span(inc.cause() == null ? "" : inc.cause());
                cause.getStyle().set("overflow", "hidden").set("text-overflow", "ellipsis").set("white-space", "nowrap");
                HorizontalLayout item = new HorizontalLayout(when, cause);
                item.setWidthFull();
                item.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
                item.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)");
                details.add(item);
            }
        }
        return details;
    }

    private Component uptimeChart(MonitorHistory history) {
        List<Double> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        for (HistoryBucket b : history.buckets()) {
            values.add(b.uptimePercent());
            colors.add(b.uptimePercent() >= 99.9 ? SvgCharts.UP : b.uptimePercent() >= 95 ? SvgCharts.WARN : SvgCharts.DOWN);
            tips.add(hour.format(b.bucketStart()) + " — " + b.uptimePercent() + "% (" + b.totalChecks() + " checagens)");
        }
        return chartBlock("Disponibilidade (%)", SvgCharts.bars(values, 100, colors, tips), history);
    }

    private Component latencyChart(MonitorHistory history) {
        List<Double> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        double max = 1;
        for (HistoryBucket b : history.buckets()) {
            values.add(b.avgLatencyMs());
            colors.add(SvgCharts.PRIMARY);
            tips.add(hour.format(b.bucketStart()) + " — " + Math.round(b.avgLatencyMs()) + "ms médio (p95 "
                    + Math.round(b.p95LatencyMs()) + "ms)");
            max = Math.max(max, b.avgLatencyMs());
        }
        return chartBlock("Latência média (ms) — máx. " + Math.round(max) + "ms", SvgCharts.bars(values, max, colors, tips), history);
    }

    private Component chartBlock(String title, String svg, MonitorHistory history) {
        Span label = new Span(title);
        label.getStyle().set("color", MUTED).set("font-size", "var(--lumo-font-size-xs)").set("font-weight", "500")
                .set("display", "block").set("margin-bottom", "var(--lumo-space-xs)");
        List<HistoryBucket> buckets = history.buckets();
        Span first = new Span(hour.format(buckets.get(0).bucketStart()));
        Span last = new Span(hour.format(buckets.get(buckets.size() - 1).bucketStart()));
        HorizontalLayout axis = new HorizontalLayout(first, last);
        axis.setWidthFull();
        axis.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        axis.getStyle().set("color", MUTED).set("font-size", "10px");
        return new Div(label, new Html("<div>" + svg + "</div>"), axis);
    }

    // ------------------------------------------------------------------ utilitários

    private static Div card() {
        Div div = new Div();
        div.setWidthFull();
        div.getStyle().set("background", "var(--lumo-base-color)")
                .set("border", "1px solid var(--lumo-contrast-10pct)")
                .set("border-radius", "var(--lumo-border-radius-l)")
                .set("padding", "var(--lumo-space-m)")
                .set("box-sizing", "border-box");
        return div;
    }

    private static String humanDuration(Instant from, Instant to) {
        Duration d = Duration.between(from, to);
        long days = d.toDays();
        long hours = d.toHoursPart();
        long minutes = d.toMinutesPart();
        if (days > 0) {
            return days + " d " + hours + " h";
        }
        if (hours > 0) {
            return hours + " h " + minutes + " min";
        }
        return d.toMinutes() > 0 ? minutes + " min" : d.toSeconds() + " s";
    }

    private void applyZone(ZoneId zone) {
        dateTime = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(zone);
        hour = DateTimeFormatter.ofPattern("HH:mm").withZone(zone);
    }

    private static Span metric(String text, String width, String tooltip) {
        Span span = new Span(text);
        span.getElement().setAttribute("title", tooltip);
        span.getStyle().set("width", width).set("text-align", "right").set("flex-shrink", "0")
                .set("font-family", "var(--lumo-font-family-monospace, monospace)").set("font-size", "var(--lumo-font-size-s)");
        return span;
    }

    private static String statusColor(String status) {
        return switch (status) {
            case "up" -> SvgCharts.UP;
            case "down" -> SvgCharts.DOWN;
            case "pending" -> SvgCharts.WARN;
            default -> "var(--lumo-contrast-50pct)";
        };
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case "up" -> "Online";
            case "down" -> "Fora do ar";
            case "pending" -> "Aguardando primeira checagem";
            default -> "Monitoramento pausado";
        };
    }

    private static String badgeVariant(String status) {
        return switch (status) {
            case "up" -> "success";
            case "down" -> "error";
            case "pending" -> "warning";
            default -> "contrast";
        };
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static void toast(String message, NotificationVariant variant) {
        Notification n = Notification.show(message, 4000, Notification.Position.TOP_END);
        n.addThemeVariants(variant);
    }

    // ------------------------------------------------------------------ tempo real

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        UI ui = attachEvent.getUI();
        refresh();

        // Datas no fuso do navegador (o servidor/Docker normalmente roda em UTC).
        ui.getPage().executeJs("return Intl.DateTimeFormat().resolvedOptions().timeZone")
                .then(String.class, tz -> {
                    try {
                        applyZone(ZoneId.of(tz));
                        refresh();
                    } catch (DateTimeException ignored) {
                        // mantém o fuso do servidor
                    }
                });

        unsubscribe = events.subscribe(event -> {
            if (!user.getId().equals(event.userId())) {
                return;
            }
            try {
                if (event.type() == MonitorEvents.Type.CHECK) {
                    // Checagens são frequentes: agrupa tudo o que chegar na janela em uma única atualização.
                    if (refreshQueued.compareAndSet(false, true)) {
                        CompletableFuture.runAsync(() -> {
                            try {
                                ui.access(() -> {
                                    refreshQueued.set(false);
                                    refresh();
                                });
                            } catch (UIDetachedException ignored) {
                                refreshQueued.set(false);
                            }
                        }, CompletableFuture.delayedExecutor(REFRESH_COALESCE_MS, TimeUnit.MILLISECONDS));
                    }
                    return;
                }
                ui.access(() -> {
                    refresh();
                    if (event.type() == MonitorEvents.Type.INCIDENT_OPENED) {
                        toast("🚨 " + event.monitorName() + " está fora do ar: " + event.cause(),
                                NotificationVariant.LUMO_ERROR);
                    } else if (event.type() == MonitorEvents.Type.INCIDENT_RESOLVED) {
                        toast("✅ " + event.monitorName() + " voltou a ficar disponível",
                                NotificationVariant.LUMO_SUCCESS);
                    }
                });
            } catch (UIDetachedException ignored) {
                refreshQueued.set(false);
            }
        });

        // Rede de segurança caso o canal de push seja interrompido (proxy, rede instável etc.).
        ui.setPollInterval(30_000);
        pollRegistration = ui.addPollListener(e -> refresh());
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        unsubscribe.run();
        unsubscribe = () -> { };
        if (pollRegistration != null) {
            pollRegistration.remove();
            pollRegistration = null;
        }
        detachEvent.getUI().setPollInterval(-1);
    }
}
