package com.dsg.nexusmod.osgi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Registro de handlers para pontos de extensão do host. Substitui o
 * {@code registerPluginOrder} do bootstrap: novos pontos de extensão são
 * adicionados por configuração, sem editar o {@code Main}.
 *
 * <p>Mantém, para cada tipo de ponto de extensão PF4J (por exemplo,
 * {@link com.dsg.nexusmod.ui.ScreenProvider},
 * {@link com.dsg.nexusmod.ui.SidePanelProvider},
 * {@link com.dsg.nexusmod.ui.FooterActionProvider},
 * {@link com.dsg.nexusmod.ui.HeaderContributionProvider},
 * {@link com.dsg.nexusmod.events.ObserverExtension}), um par de handlers
 * {@code onLoad} e {@code onUnload}. Quando um plugin é carregado, o host
 * chama {@link #load(Class, Object, Plugin)}; no unload/remoção, chama
 * {@link #unload(Class, Object, Plugin)} ou
 * {@link #unloadAll(Object, Plugin)}.</p>
 *
 * <p>A instância é criada e configurada no composition root antes do
 * carregamento dos plugins. Não é thread-safe: o registro ocorre na
 * inicialização e as chamadas de load/unload seguem o ciclo de vida do
 * gerenciador de plugins do host.</p>
 *
 * @see PluginExtensionRegistry
 * @see Plugin
 */
public final class ExtensionPointRegistry {

	/**
	 * Par de handlers associados a um tipo de ponto de extensão.
	 *
	 * @param <T>      tipo da extensão
	 * @param type     classe do ponto de extensão
	 * @param onLoad   handler chamado no carregamento da extensão; pode ser
	 *                 {@code null}
	 * @param onUnload handler chamado no descarregamento da extensão; pode ser
	 *                 {@code null}
	 */
	private record Entry<T>(Class<T> type, BiConsumer<T, Plugin> onLoad, BiConsumer<T, Plugin> onUnload) {
	}

	/** Mapa ordenado de tipo de extensão para o par de handlers registrados. */
	private final Map<Class<?>, Entry<?>> entries = new LinkedHashMap<>();

	/**
	 * Registra (ou substitui) o handler de carregamento para um tipo de ponto
	 * de extensão, preservando um eventual handler de unload já registrado.
	 *
	 * @param <T>     tipo do ponto de extensão
	 * @param type    classe do ponto de extensão; não pode ser {@code null}
	 * @param handler handler que recebe a extensão e o plugin dono no load
	 * @return esta instância, para encadeamento
	 * @throws NullPointerException se {@code type} for {@code null}
	 */
	public <T> ExtensionPointRegistry register(Class<T> type, BiConsumer<T, Plugin> handler) {
		Objects.requireNonNull(type, "type");
		Entry<?> current = entries.get(type);
		BiConsumer<T, Plugin> unload = current == null ? null : castConsumer(current.onUnload());
		entries.put(type, new Entry<>(type, handler, unload));
		return this;
	}

	/**
	 * Registra (ou substitui) o handler de descarregamento para um tipo de
	 * ponto de extensão, preservando um eventual handler de load já registrado.
	 *
	 * @param <T>     tipo do ponto de extensão
	 * @param type    classe do ponto de extensão; não pode ser {@code null}
	 * @param handler handler que recebe a extensão e o plugin dono no unload
	 * @return esta instância, para encadeamento
	 * @throws NullPointerException se {@code type} for {@code null}
	 */
	public <T> ExtensionPointRegistry registerUnload(Class<T> type, BiConsumer<T, Plugin> handler) {
		Objects.requireNonNull(type, "type");
		Entry<?> current = entries.get(type);
		BiConsumer<T, Plugin> load = current == null ? null : castConsumer(current.onLoad());
		entries.put(type, new Entry<>(type, load, handler));
		return this;
	}

	/**
	 * Retorna os tipos de ponto de extensão registrados.
	 *
	 * @return conjunto imutável com as classes de extensão registradas
	 */
	public Set<Class<?>> types() {
		return Set.copyOf(entries.keySet());
	}

	/**
	 * Aciona o handler de carregamento registrado para o tipo informado.
	 *
	 * <p>Se não houver handler de load para o tipo, retorna sem efeito.
	 * Exceções {@link RuntimeException} do handler são propagadas ao chamador
	 * (normalmente o carregador de plugins).</p>
	 *
	 * @param type      classe do ponto de extensão que está sendo carregado
	 * @param extension instância da extensão contribuída pelo plugin
	 * @param plugin    plugin dono da extensão
	 */
	@SuppressWarnings("unchecked")
	public void load(Class<?> type, Object extension, Plugin plugin) {
		Entry<Object> entry = (Entry<Object>) entries.get(type);
		if (entry == null || entry.onLoad() == null) {
			return;
		}
		try {
			entry.onLoad().accept(extension, plugin);
		} catch (RuntimeException e) {
			throw e;
		}
	}

	/**
	 * Aciona os handlers de descarregamento cujo tipo registrado é compatível
	 * com o tipo informado.
	 *
	 * <p>São considerados os handlers cujos tipos são atribuíveis a partir de
	 * {@code type} ({@code entryType.isAssignableFrom(type)}), permitindo que
	 * um handler genérico trate subtipos. Erros de handlers individuais são
	 * sobrescritos para que a limpeza dos demais continue.</p>
	 *
	 * @param type      classe do ponto de extensão
	 * @param extension instância da extensão descarregada
	 * @param plugin    plugin dono da extensão
	 */
	public void unload(Class<?> type, Object extension, Plugin plugin) {
		List<Entry<?>> targets = new ArrayList<>();
		for (Entry<?> entry : entries.values()) {
			if (entry.type().isAssignableFrom(type)) {
				targets.add(entry);
			}
		}
		for (Entry<?> entry : targets) {
			unloadEntry(entry, extension, plugin);
		}
	}

	/**
	 * Aciona todos os handlers de descarregamento compatíveis com a extensão
	 * informada.
	 *
	 * <p>Se {@code extension} for {@code null}, não faz nada. Para cada handler
	 * cujo tipo é instância da extensão, delega a
	 * {@link #unloadEntry(Entry, Object, Plugin)}.</p>
	 *
	 * @param extension instância da extensão descarregada; pode ser {@code null}
	 * @param plugin    plugin dono da extensão
	 */
	@SuppressWarnings("unchecked")
	public void unloadAll(Object extension, Plugin plugin) {
		if (extension == null) {
			return;
		}
		for (Entry<?> entry : entries.values()) {
			if (entry.type().isInstance(extension)) {
				unloadEntry((Entry<Object>) entry, extension, plugin);
			}
		}
	}

	/**
	 * Executa o handler de unload de uma entrada, ignorando exceções.
	 *
	 * @param entry     entrada cujo handler de unload será executado
	 * @param extension instância da extensão descarregada
	 * @param plugin    plugin dono da extensão
	 */
	@SuppressWarnings("unchecked")
	private void unloadEntry(Entry<?> entry, Object extension, Plugin plugin) {
		BiConsumer<Object, Plugin> onUnload = (BiConsumer<Object, Plugin>) entry.onUnload();
		if (onUnload == null) {
			return;
		}
		try {
			onUnload.accept(extension, plugin);
		} catch (RuntimeException e) {
			// Um erro em um handler de unload não deve impedir os demais.
		}
	}

	/**
	 * Faz o cast não verificado de um consumidor de classe bruta para o tipo
	 * genérico desejado.
	 *
	 * @param <T>      tipo alvo do consumidor
	 * @param consumer consumidor com tipo bruto
	 * @return o mesmo consumidor tipado
	 */
	@SuppressWarnings("unchecked")
	private static <T> BiConsumer<T, Plugin> castConsumer(BiConsumer<?, Plugin> consumer) {
		return (BiConsumer<T, Plugin>) consumer;
	}
}
