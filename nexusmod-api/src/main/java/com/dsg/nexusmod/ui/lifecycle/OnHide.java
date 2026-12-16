package com.dsg.nexusmod.ui.lifecycle;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca o método chamado quando o controller deixa de ser exibido.
 *
 * <p>Invocado pelo despachante de ciclo de vida ao ocultar a tela/painel,
 * permitindo pausar temporizadores, liberar recursos temporários ou salvar
 * estado. O método pode receber ou não parâmetros, conforme o despachante; a
 * anotação não possui elementos e é retida em runtime.</p>
 *
 * @see OnInit
 * @see OnChange
 * @see OnDispose
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnHide {
}
