package com.chickenmonitor.dto.response;

public record ActorResponse(Long actorId, String externalCode, String typeActor, String name,
                            Integer mode, Integer status, Long deviceId) {
}