package com.zor07.tgdemo.service.bot.handler.message;

import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;

@Service
public class StartMessageHandler  {

    public SendMessage handle(Long chatId) {
        return SendMessage
                .builder()
                .chatId(chatId)
                .text("你好！我会帮你记住重要的事情。只需告诉我你需要提醒什么。")
                .build();
    }
}
