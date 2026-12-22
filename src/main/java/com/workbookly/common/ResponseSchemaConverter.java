package com.workbookly.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.Schema;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.lang.reflect.RecordComponent;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

@Component
public class ResponseSchemaConverter implements ModelConverter {

    private static final String NULL_TYPE = "null";

    @Override
    public Schema<?> resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        Schema<?> resolved = chain.next().resolve(type, context, chain);
        Class<?> rawType = Json.mapper().constructType(type.getType()).getRawClass();
        if (resolved != null && rawType.isRecord() && !rawType.isAnnotationPresent(JsonInclude.class)) {
            describeComponents(rawType, modelOf(resolved, context));
        }
        return resolved;
    }

    private Schema<?> modelOf(Schema<?> schema, ModelConverterContext context) {
        if (schema.get$ref() == null) {
            return schema;
        }
        String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
        return context.getDefinedModels().getOrDefault(name, schema);
    }

    private void describeComponents(Class<?> recordType, Schema<?> model) {
        if (model.getProperties() == null) {
            return;
        }
        for (RecordComponent component : recordType.getRecordComponents()) {
            model.addRequiredItem(component.getName());
            if (component.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
                model.getProperties().computeIfPresent(component.getName(), (name, property) -> nullable(property));
            }
        }
    }

    private Schema<?> nullable(Schema<?> property) {
        if (property.get$ref() != null) {
            return new JsonSchema().oneOf(List.of(property, new JsonSchema().types(Set.of(NULL_TYPE))));
        }
        if (property.getOneOf() == null) {
            property.addType(NULL_TYPE);
        }
        return property;
    }
}
