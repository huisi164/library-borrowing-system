package com.example.library.entity;

import com.example.library.dto.BookImport;
import java.beans.Introspector;
import java.io.Serializable;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EntityBeanTest {
    @Test void allEntityPropertiesCanBeReadAndWritten() throws Exception {
        var values = Map.<Class<?>, Object>of(
                long.class, 23L, Long.class, 7L, String.class, "测试", int.class, 4,
                Role.class, Role.ADMIN, LocalDate.class, LocalDate.of(2026, 1, 1),
                LocalDateTime.class, LocalDateTime.of(2026, 1, 1, 12, 0),
                Publication.class, new Publication("080442957X", "出版社", null, 3));
        for (Class<?> type : List.of(Book.class, BorrowRecord.class, User.class, Category.class, Publication.class)) {
            Object bean = type.getConstructor().newInstance();
            assertInstanceOf(Serializable.class, bean);
            var properties = Introspector.getBeanInfo(type, Object.class).getPropertyDescriptors();
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                assertTrue(Modifier.isPrivate(field.getModifiers()), field.toString());
                assertTrue(java.util.Arrays.stream(properties).anyMatch(p -> p.getName().equals(field.getName())),
                        field.toString());
            }
            for (var property : properties) {
                String label = type.getSimpleName() + "." + property.getName();
                assertNotNull(property.getReadMethod(), label);
                assertNotNull(property.getWriteMethod(), label);
                Object value = property.getPropertyType() == boolean.class
                        ? !(boolean) property.getReadMethod().invoke(bean) : values.get(property.getPropertyType());
                assertNotNull(value, label);
                property.getWriteMethod().invoke(bean, value);
                assertEquals(value, property.getReadMethod().invoke(bean), label);
            }
        }
    }

    @Test void bookAndPreviewKeepIndependentPublicationData() {
        Book book = new Book();
        Book other = new Book();
        book.setMinScore(4);
        assertEquals(4, book.getPublication().getMinScore());
        assertEquals(1, other.getMinScore());
        assertEquals(1, Publication.DEFAULT.getMinScore());

        var line = new BookImport.Line(2, "书名", "作者", "", null, "1",
                BookImport.Status.ADD, "新增", book.getPublication());
        book.setMinScore(2);
        line.data().setMinScore(5);
        assertEquals(4, line.data().getMinScore());
    }
}
