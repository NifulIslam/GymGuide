package com.gymguide.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

public final class EncryptedConverters {

    private EncryptedConverters() {
    }

    @Converter
    public static class StringConverter implements AttributeConverter<String, String> {
        @Override
        public String convertToDatabaseColumn(String value) {
            return value == null ? null : FieldCrypto.get().encrypt(value);
        }

        @Override
        public String convertToEntityAttribute(String db) {
            return db == null ? null : FieldCrypto.get().decrypt(db);
        }
    }

    @Converter
    public static class IntegerConverter implements AttributeConverter<Integer, String> {
        @Override
        public String convertToDatabaseColumn(Integer value) {
            return value == null ? null : FieldCrypto.get().encrypt(value.toString());
        }

        @Override
        public Integer convertToEntityAttribute(String db) {
            return db == null ? null : Integer.valueOf(FieldCrypto.get().decrypt(db));
        }
    }

    @Converter
    public static class DoubleConverter implements AttributeConverter<Double, String> {
        @Override
        public String convertToDatabaseColumn(Double value) {
            return value == null ? null : FieldCrypto.get().encrypt(value.toString());
        }

        @Override
        public Double convertToEntityAttribute(String db) {
            return db == null ? null : Double.valueOf(FieldCrypto.get().decrypt(db));
        }
    }
}
