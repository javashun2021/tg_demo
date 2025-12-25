package com.zor07.tgdemo.service.bot.handler.registration;

import com.zor07.tgdemo.entity.Client;
import com.zor07.tgdemo.enums.RegistrationState;
import com.zor07.tgdemo.service.ClientService;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

@Service
public class AskBirthDateRegistrationHandler implements RegistrationHandler {

    private final ClientService clientService;
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public AskBirthDateRegistrationHandler(ClientService clientService) {
        this.clientService = clientService;
    }

    @Override
    public SendMessage handle(String dateString, Long chatId, Client client) {
        try {
            LocalDate birthDate = LocalDate.parse(dateString, formatter);
            client.setBirthday(birthDate);
            client.setRegistrationState(RegistrationState.ASK_EMAIL.name());
            clientService.save(client);
            return SendMessage.builder()
                    .chatId(chatId)
                    .text("太棒了！只剩下输入你的邮箱了")
                    .build();
        } catch (DateTimeParseException e) {
            return SendMessage
                    .builder()
                    .chatId(chatId)
                    .text("哇……这看起来不像日期……再试一次，请使用格式 DD.MM.YYYY")
                    .build();
        }
    }
}
