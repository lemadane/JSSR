package com.jssr.spring;

import com.jssr.core.JssrComponent;
import com.jssr.core.ComponentTypes;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.lang.NonNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Spring MVC converter rendering interface-based and annotated components as HTML.
 */
public class JssrConverter extends AbstractHttpMessageConverter<Object> {

    public JssrConverter() {
        super(new MediaType("text", "html", StandardCharsets.UTF_8));
    }

    @Override
    protected boolean supports(@NonNull Class<?> clazz) {
        return ComponentTypes.isComponentClass(clazz);
    }

    @Override
    @NonNull
    protected Object readInternal(@NonNull Class<?> clazz, @NonNull HttpInputMessage inputMessage)
            throws IOException, HttpMessageNotReadableException {
        throw new UnsupportedOperationException("Reading HTTP body into JssrComponent is not supported.");
    }

    @Override
    protected void writeInternal(@NonNull Object component, @NonNull HttpOutputMessage outputMessage)
            throws IOException, HttpMessageNotWritableException {
        String html = JssrComponent.render(component);
        outputMessage.getBody().write(html.getBytes(StandardCharsets.UTF_8));
    }
}
