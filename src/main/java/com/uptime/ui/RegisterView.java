package com.uptime.ui;

import java.util.Set;

import com.uptime.dto.RegisterRequest;
import com.uptime.service.ApiException;
import com.uptime.service.AuthRateLimiter;
import com.uptime.service.UserService;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

@Route("register")
@PageTitle("Criar conta | Uptime")
@AnonymousAllowed
public class RegisterView extends VerticalLayout {

    public RegisterView(UserService users, Validator validator, AuthRateLimiter rateLimiter) {
        setSizeFull();
        setAlignItems(FlexComponent.Alignment.CENTER);
        setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);

        H2 title = new H2("Crie sua conta");
        title.getStyle().set("margin", "0");
        Paragraph hint = new Paragraph("Leva menos de um minuto.");
        hint.getStyle().set("color", "var(--lumo-secondary-text-color)").set("margin", "0");

        EmailField email = new EmailField("E-mail");
        email.setWidth("320px");
        email.setRequiredIndicatorVisible(true);
        PasswordField password = new PasswordField("Senha");
        password.setWidth("320px");
        password.setHelperText("Mínimo de 8 caracteres");
        password.setRequiredIndicatorVisible(true);

        Button submit = new Button("Criar conta");
        submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        submit.setWidth("320px");
        submit.addClickShortcut(com.vaadin.flow.component.Key.ENTER);
        submit.addClickListener(e -> {
            RegisterRequest request = new RegisterRequest(email.getValue(), password.getValue());
            Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(request);
            if (!violations.isEmpty()) {
                error(violations.iterator().next().getMessage());
                return;
            }
            try {
                rateLimiter.checkRegister(clientIp());
                users.register(request.email(), request.password());
            } catch (ApiException ex) {
                error(ex.getMessage());
                return;
            }
            Notification n = Notification.show("Conta criada! Faça login para continuar.", 4000,
                    Notification.Position.TOP_END);
            n.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
            UI.getCurrent().navigate(LoginView.class);
        });

        add(title, hint, email, password, submit, new RouterLink("Já tem conta? Entrar", LoginView.class));
    }

    private static String clientIp() {
        VaadinRequest request = VaadinRequest.getCurrent();
        return request == null ? null : request.getRemoteAddr();
    }

    private static void error(String message) {
        Notification n = Notification.show(message, 5000, Notification.Position.TOP_END);
        n.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
