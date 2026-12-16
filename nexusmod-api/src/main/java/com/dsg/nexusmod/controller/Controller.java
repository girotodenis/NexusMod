package com.dsg.nexusmod.controller;

/**
 * Interface marcadora base para controllers da API de plugins.
 *
 * <p>Um controller representa um componente de apresentação/comportamento
 * (tela, painel ou adaptador) associado a uma extensão de plugin. A API não
 * obriga o uso de Swing nem de qualquer toolkit gráfico: a implementação
 * concreta vive no plugin ou na camada de apresentação ({@code nexusmod-presentation}),
 * enquanto o host se encarrega de renderizar o objeto devolvido.</p>
 *
 * <p>Esta interface não declara métodos; seu propósito é fornecer um tipo
 * comum e seguro para assinaturas que aceitam qualquer controller, como
 * {@link ControllerContent}. Implementações devem preferencialmente estender
 * {@link ControllerContent} quando expõem um componente visual.</p>
 */
public interface Controller {

}
