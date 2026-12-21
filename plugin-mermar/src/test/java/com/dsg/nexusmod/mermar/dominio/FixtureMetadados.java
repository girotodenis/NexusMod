package com.dsg.nexusmod.mermar.dominio;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Fixtures de teste (`fixture-teste-*`) da Sessão 01 para metadados opcionais. */
final class FixtureMetadados {

	private static final String DIRETORIO = "mermar/catalogos/";

	private FixtureMetadados() {
	}

	static Catalogo catalogo() {
		ClassLoader base = FixtureMetadados.class.getClassLoader();
		ClassLoader comFixtures = new ClassLoader(base) {
			@Override
			public InputStream getResourceAsStream(String name) {
				if (name != null && name.startsWith(DIRETORIO)) {
					InputStream fixture = base.getResourceAsStream(
							DIRETORIO + "fixture-teste-" + name.substring(DIRETORIO.length()));
					if (fixture != null) {
						return fixture;
					}
				}
				return super.getResourceAsStream(name);
			}
		};
		return Catalogo.carregar(comFixtures);
	}

	static Catalogo catalogoComMapa(String mapaXml) {
		return carregarArquivo("mapa.xml", mapaXml);
	}

	static Catalogo catalogoComCartas(String cartasXml) {
		return carregarArquivo("cartas.xml", cartasXml);
	}

	private static Catalogo carregarArquivo(String arquivo, String conteudo) {
		ClassLoader base = FixtureMetadados.class.getClassLoader();
		ClassLoader comArquivo = new ClassLoader(base) {
			@Override
			public InputStream getResourceAsStream(String name) {
				if (name != null && (DIRETORIO + arquivo).equals(name)) {
					return new ByteArrayInputStream(conteudo.getBytes(StandardCharsets.UTF_8));
				}
				return super.getResourceAsStream(name);
			}
		};
		return Catalogo.carregar(comArquivo);
	}
}
