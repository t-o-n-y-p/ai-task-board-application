package com.taskboard.backend.user;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Неверное имя пользователя или пароль");
    }
}
