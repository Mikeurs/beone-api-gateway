package com.beigene.beone.gateway.util;

import com.beigene.beone.framework.constant.exception.BeoneException;
import com.beigene.beone.framework.constant.model.BeoneGlobalResultCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.TimeZone;

public class JsonUtil {
    public static final ObjectMapper mapper = new ObjectMapper();
    static{
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.setDateFormat(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss"));
        mapper.setTimeZone(TimeZone.getTimeZone("UTC"));
    }

    public static ObjectMapper getObjectMapper(){
        return mapper;
    }

    public static String serialize(Object o){
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw BeoneException.of(BeoneGlobalResultCode.JSON_SERIALIZE_ERROR);
        }
    }

    public static <T> T deserialize(String jsonString, Class<T> clazz){
        try {
            return mapper.readValue(jsonString, clazz);
        } catch (JsonProcessingException e) {
            throw BeoneException.of(BeoneGlobalResultCode.JSON_DESERIALIZE_ERROR);
        }
    }

    public static <T> T deserialize(byte[] json, Class<T> clazz){
        try {
            return mapper.readValue(json, clazz);
        } catch (IOException e) {
            throw BeoneException.of(BeoneGlobalResultCode.JSON_DESERIALIZE_ERROR);
        }
    }
}
