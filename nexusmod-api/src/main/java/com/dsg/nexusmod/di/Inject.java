package com.dsg.nexusmod.di;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um campo ou construtor a ser injetado pelo composition root.
 *
 * <p>Usada pelo container de injeção leve da aplicação (por exemplo,
 * {@code ApplicationComposer}) para identificar pontos de injeção em serviços
 * e componentes. Anotações são retidas em runtime
 * ({@link java.lang.annotation.RetentionPolicy#RUNTIME}) para inspeção
 * reflexiva.</p>
 *
 * <p>Campos anotados devem ser preferencialmente {@code private} e apenas
 * atribuídos pelo container; construtores anotados indicam que todas as suas
 * dependências devem ser resolvidas pelo container. A injeção em campos não é
 * segura para uso antes da conclusão da montagem do grafo.</p>
 *
 * @see Service
 * @see Provides
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.CONSTRUCTOR })
public @interface Inject {
}
