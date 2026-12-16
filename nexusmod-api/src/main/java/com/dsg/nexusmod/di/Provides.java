package com.dsg.nexusmod.di;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um método de fábrica do {@code ApplicationComposer}.
 *
 * <p>Métodos anotados com {@code @Provides} declaram como uma dependência é
 * construída e registrada no container; são tipicamente usados para
 * instâncias que exigem configuração (sessão de banco, barramento de eventos,
 * serviços de atualização etc.). A anotação é retida em runtime para leitura
 * via reflexão e só pode ser aplicada a métodos.</p>
 *
 * <p>O container deve chamar esses métodos uma única vez durante a montagem
 * (escopo singleton) ou conforme a estratégia definida pela aplicação.</p>
 *
 * @see Service
 * @see Inject
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Provides {
}
