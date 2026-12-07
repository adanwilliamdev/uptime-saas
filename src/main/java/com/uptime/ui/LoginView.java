package com.uptime.ui;

import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

@Route("login")
@PageTitle("Entrar | Uptime")
@AnonymousAllowed
public class LoginView extends VerticalLayout implements BeforeEnterObserver {

    private final LoginForm login = new LoginForm();

    public LoginView() {
        setSizeFull();
        setAlignItems(FlexComponent.Alignment.CENTER);
        setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);

        LoginI18n i18n = LoginI18n.createDefault();
        i18n.getForm().setTitle("Entrar");
        i18n.getForm().setUsername("E-mail");
        i18n.getForm().setPassword("Senha");
        i18n.getForm().setSubmit("Entrar");
        i18n.getErrorMessage().setTitle("Credenciais inválidas");
        i18n.getErrorMessage().setMessage("Verifique o e-mail e a senha e tente novamente.");
        login.setI18n(i18n);
        login.setAction("login");
        login.setForgotPasswordButtonVisible(false);

        H2 title = new H2("Saiba antes dos seus clientes.");
        title.getStyle().set("margin", "0").set("text-align", "center");
        Paragraph subtitle = new Paragraph(
                "Verificações contínuas dos seus endpoints, com histórico de latência e disponibilidade.");
        subtitle.getStyle().set("color", "var(--lumo-secondary-text-color)").set("text-align", "center")
                .set("max-width", "420px");

        add(new Html("<div>" + SvgCharts.pulseMark(48) + "</div>"), title, subtitle, login,
                new RouterLink("Não tem conta? Criar conta", RegisterView.class));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (event.getLocation().getQueryParameters().getParameters().containsKey("error")) {
            login.setError(true);
        }
    }
}
