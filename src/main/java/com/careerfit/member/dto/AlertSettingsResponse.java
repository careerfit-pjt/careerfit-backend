package com.careerfit.member.dto;

import com.careerfit.member.entity.UserProfile;

/** PATCH /me/alert-settings 응답 */
public record AlertSettingsResponse(boolean alertEnabled, int alertMinScore) {

    public static AlertSettingsResponse of(UserProfile profile) {
        return new AlertSettingsResponse(profile.getAlertEnabled(), profile.getAlertMinScore());
    }
}
