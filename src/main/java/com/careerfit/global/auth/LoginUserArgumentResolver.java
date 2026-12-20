package com.careerfit.global.auth;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * @LoginUser Long userId 에 AuthInterceptor 가 담아 둔 회원 번호를 넣는다.
 * @LoginUser(required = false) 이고 토큰이 없었으면 null 을 넣는다.
 */
@Component
public class LoginUserArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(LoginUser.class)
                && Long.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Object userId = webRequest.getAttribute(AuthInterceptor.USER_ID_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (userId == null) {
            if (!parameter.getParameterAnnotation(LoginUser.class).required()) {
                return null; // 로그인 선택 + 비로그인 손님
            }
            // 인터셉터가 안 걸린 주소에 @LoginUser 를 쓴 경우: 로그인 안 한 것으로 본다
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }
}
