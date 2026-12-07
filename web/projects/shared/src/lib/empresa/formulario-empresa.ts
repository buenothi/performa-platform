import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  FormControl,
  FormGroupDirective,
  NgForm,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { NgTemplateOutlet } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { ErrorStateMatcher } from '@angular/material/core';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute } from '@angular/router';
import { ConsultasApi, mensagemDeErro } from '../api';
import {
  DadosCadastrais,
  Endereco,
  ORIGENS,
  PORTES,
  SEGMENTOS,
  TipoEndereco,
  UFS,
  opcoes,
} from '../modelo';

const CAMPOS_OBRIGATORIOS = ['cep', 'logradouro', 'numero', 'municipio', 'uf'] as const;
const CAMPOS_ENDERECO = [...CAMPOS_OBRIGATORIOS, 'complemento', 'bairro', 'codigoIbge'] as const;

const ROTULOS_ENDERECO: Record<(typeof CAMPOS_OBRIGATORIOS)[number], string> = {
  cep: 'CEP',
  logradouro: 'Logradouro',
  numero: 'Número',
  municipio: 'Município',
  uf: 'UF',
};

/** Item do resumo de erros: o rótulo do campo e o id do elemento que recebe o foco. */
export interface ErroDeCampo {
  rotulo: string;
  id: string;
}

/** Endereço é opcional; se começou a preencher, precisa dos campos obrigatórios. */
function enderecoCompleto(grupo: AbstractControl): ValidationErrors | null {
  const v = grupo.value as Record<string, string | null>;
  const algum = CAMPOS_ENDERECO.some((c) => (v[c] ?? '').toString().trim() !== '');
  if (!algum) return null;
  const faltando = CAMPOS_OBRIGATORIOS.filter((c) => (v[c] ?? '').toString().trim() === '');
  const cep = (v['cep'] ?? '').replace(/\D/g, '');
  if (cep && cep.length !== 8) faltando.push('cep');
  return faltando.length ? { enderecoIncompleto: faltando } : null;
}

/** Mostra erro no campo do endereço quando o grupo diz que ele falta. */
class FaltaNoEndereco implements ErrorStateMatcher {
  constructor(private readonly campo: string) {}

  isErrorState(control: FormControl | null, form: FormGroupDirective | NgForm | null): boolean {
    const grupo = control?.parent;
    const faltando = (grupo?.errors?.['enderecoIncompleto'] as string[] | undefined) ?? [];
    const tocado = !!control && (control.touched || !!form?.submitted);
    return tocado && faltando.includes(this.campo);
  }
}

/**
 * Formulário da ficha da empresa, usado pelo time (Service Manager) e pelo cliente (Smart Cloud).
 * Não chama a API de empresas: devolve os dados em {@link salvar} e quem usa decide o que fazer.
 */
@Component({
  selector: 'pf-formulario-empresa',
  imports: [
    NgTemplateOutlet,
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './formulario-empresa.html',
  styleUrl: './formulario-empresa.scss',
})
export class FormularioEmpresa {
  readonly valorInicial = input<DadosCadastrais | null>(null);
  readonly timePerforma = input(false);
  readonly enviando = input(false);
  readonly erro = input<string | null>(null);
  readonly rotuloSalvar = input('Salvar');
  /** Erros de campos que ficam fora deste formulário (ex.: o CNPJ na Nova empresa); entram no mesmo resumo. */
  readonly errosExternos = input<ErroDeCampo[]>([]);
  /** Avisa toda tentativa de salvar, válida ou não, para quem usa marcar os próprios campos. */
  readonly tentouSalvar = output<void>();
  readonly salvar = output<DadosCadastrais>();
  readonly cancelar = output<void>();

  private readonly consultas = inject(ConsultasApi);
  private readonly elemento = inject(ElementRef<HTMLElement>);
  private readonly fb = inject(FormBuilder);
  private readonly rota = inject(ActivatedRoute, { optional: true });
  private focouCampoDaUrl = false;

  protected readonly segmentos = opcoes(SEGMENTOS);
  protected readonly portes = opcoes(PORTES);
  protected readonly origens = opcoes(ORIGENS);
  protected readonly ufs = UFS;
  protected readonly resumoErros = signal<ErroDeCampo[] | null>(null);
  protected readonly buscandoCep = signal<TipoEndereco | null>(null);
  protected readonly avisoCep = signal<Partial<Record<string, string>>>({});
  protected readonly falta = Object.fromEntries(CAMPOS_OBRIGATORIOS.map((c) => [c, new FaltaNoEndereco(c)]));

  /** Endereço de entrega não tem campo na tela ainda; se existir, é preservado. */
  private entrega: Endereco | undefined;

  protected readonly form = this.fb.group({
    razaoSocial: ['', [Validators.required, Validators.maxLength(200)]],
    nomeFantasia: ['', Validators.maxLength(200)],
    inscricaoEstadual: ['', Validators.maxLength(20)],
    inscricaoMunicipal: ['', Validators.maxLength(20)],
    segmento: [null as string | null],
    porte: [null as string | null],
    qtdUsuarios: [null as number | null, Validators.min(0)],
    origem: [null as string | null],
    sede: this.grupoEndereco(),
    cobrancaDiferente: [false],
    cobranca: this.grupoEndereco(),
  });

  constructor() {
    effect(() => this.preencher(this.valorInicial()));
  }

  private grupoEndereco() {
    return this.fb.group(
      {
        cep: [''],
        logradouro: ['', Validators.maxLength(200)],
        numero: ['', Validators.maxLength(20)],
        complemento: ['', Validators.maxLength(100)],
        bairro: ['', Validators.maxLength(100)],
        municipio: ['', Validators.maxLength(100)],
        codigoIbge: [''],
        uf: [''],
      },
      { validators: enderecoCompleto },
    );
  }

  private preencher(d: DadosCadastrais | null): void {
    if (!d) return;
    this.focarCampoDaUrl();
    const end = (tipo: TipoEndereco) => d.enderecos.find((e) => e.tipo === tipo);
    const paraForm = (e: Endereco | undefined) => ({
      cep: e?.cep ?? '',
      logradouro: e?.logradouro ?? '',
      numero: e?.numero ?? '',
      complemento: e?.complemento ?? '',
      bairro: e?.bairro ?? '',
      municipio: e?.municipio ?? '',
      codigoIbge: e?.codigoIbge ?? '',
      uf: e?.uf ?? '',
    });
    this.entrega = end('ENTREGA');
    this.form.reset({
      razaoSocial: d.razaoSocial ?? '',
      nomeFantasia: d.nomeFantasia ?? '',
      inscricaoEstadual: d.inscricaoEstadual ?? '',
      inscricaoMunicipal: d.inscricaoMunicipal ?? '',
      segmento: d.segmento,
      porte: d.porte,
      qtdUsuarios: d.qtdUsuarios,
      origem: d.origem,
      sede: paraForm(end('SEDE')),
      cobrancaDiferente: !!end('COBRANCA'),
      cobranca: paraForm(end('COBRANCA')),
    });
  }

  /** Link de pendência (ex.: /empresa#qtd-usuarios): leva ao campo que falta assim que os dados chegam. */
  private focarCampoDaUrl(): void {
    const id = this.rota?.snapshot.fragment;
    if (!id || this.focouCampoDaUrl) return;
    this.focouCampoDaUrl = true;
    setTimeout(() => this.irPara(id));
  }

  protected irPara(id: string): void {
    const el = this.elemento.nativeElement.ownerDocument.getElementById(id) as HTMLElement | null;
    el?.scrollIntoView({ block: 'center' });
    el?.focus();
  }

  /** Busca o CEP sozinho quando completa 8 números (e ainda não foi buscado). */
  protected cepDigitado(tipo: 'SEDE' | 'COBRANCA'): void {
    const grupo = tipo === 'SEDE' ? this.form.controls.sede : this.form.controls.cobranca;
    const cep = (grupo.controls.cep.value ?? '').replace(/\D/g, '');
    if (cep.length === 8 && cep !== this.cepBuscado[tipo]) this.buscarCep(tipo);
  }

  private readonly cepBuscado: Partial<Record<TipoEndereco, string>> = {};

  protected buscarCep(tipo: 'SEDE' | 'COBRANCA'): void {
    const grupo = tipo === 'SEDE' ? this.form.controls.sede : this.form.controls.cobranca;
    const cep = (grupo.controls.cep.value ?? '').replace(/\D/g, '');
    if (cep.length !== 8) {
      this.avisoCep.update((a) => ({ ...a, [tipo]: 'Digite os 8 números do CEP.' }));
      return;
    }
    this.buscandoCep.set(tipo);
    this.cepBuscado[tipo] = cep;
    this.avisoCep.update((a) => ({ ...a, [tipo]: undefined }));
    this.consultas.cep(cep).subscribe({
      next: (r) => {
        this.buscandoCep.set(null);
        grupo.patchValue({
          cep: r.cep,
          logradouro: r.logradouro ?? grupo.controls.logradouro.value,
          bairro: r.bairro ?? grupo.controls.bairro.value,
          municipio: r.municipio ?? grupo.controls.municipio.value,
          uf: r.uf ?? grupo.controls.uf.value,
          codigoIbge: r.codigoIbge ?? '',
        });
        this.foco(`#${tipo.toLowerCase()}-numero`);
      },
      error: (e) => {
        this.buscandoCep.set(null);
        this.avisoCep.update((a) => ({
          ...a,
          [tipo]: mensagemDeErro(e, 'Não foi possível buscar o CEP agora. Preencha o endereço à mão.'),
        }));
      },
    });
  }

  protected enviar(): void {
    if (!this.form.controls.cobrancaDiferente.value) {
      this.form.controls.cobranca.reset();
    }
    this.form.markAllAsTouched();
    this.tentouSalvar.emit();
    const erros = [...this.errosExternos(), ...this.errosDoFormulario()];
    if (erros.length) {
      this.resumoErros.set(erros);
      setTimeout(() => this.foco('.resumo-erros'));
      return;
    }
    this.resumoErros.set(null);
    this.salvar.emit(this.dados());
  }

  private dados(): DadosCadastrais {
    const v = this.form.getRawValue();
    const texto = (s: string | null | undefined) => (s ?? '').trim() || null;
    const endereco = (tipo: TipoEndereco, g: typeof v.sede): Endereco | null =>
      (g.cep ?? '').trim()
        ? {
            tipo,
            cep: (g.cep ?? '').replace(/\D/g, ''),
            logradouro: (g.logradouro ?? '').trim(),
            numero: (g.numero ?? '').trim(),
            complemento: texto(g.complemento),
            bairro: texto(g.bairro),
            municipio: (g.municipio ?? '').trim(),
            codigoIbge: texto(g.codigoIbge),
            uf: (g.uf ?? '').toUpperCase(),
          }
        : null;
    const enderecos = [
      endereco('SEDE', v.sede),
      v.cobrancaDiferente ? endereco('COBRANCA', v.cobranca) : null,
      this.entrega ?? null,
    ].filter((e): e is Endereco => e !== null);
    return {
      razaoSocial: (v.razaoSocial ?? '').trim(),
      nomeFantasia: texto(v.nomeFantasia),
      inscricaoEstadual: texto(v.inscricaoEstadual),
      inscricaoMunicipal: texto(v.inscricaoMunicipal),
      segmento: v.segmento as DadosCadastrais['segmento'],
      porte: v.porte as DadosCadastrais['porte'],
      qtdUsuarios: v.qtdUsuarios ?? null,
      origem: v.origem as DadosCadastrais['origem'],
      enderecos,
    };
  }

  /** Campos inválidos na ordem da tela, com o id de cada um para o link do resumo. */
  private errosDoFormulario(): ErroDeCampo[] {
    const erros: ErroDeCampo[] = [];
    const c = this.form.controls;
    if (c.razaoSocial.invalid) erros.push({ rotulo: 'Razão social ou nome', id: 'razao-social' });
    if (c.qtdUsuarios.invalid) erros.push({ rotulo: 'Quantidade de usuários', id: 'qtd-usuarios' });
    const endereco = (grupo: typeof c.sede, prefixo: string, titulo: string) => {
      const faltando = new Set((grupo.errors?.['enderecoIncompleto'] as string[] | undefined) ?? []);
      for (const campo of CAMPOS_OBRIGATORIOS) {
        if (faltando.has(campo)) erros.push({ rotulo: `${ROTULOS_ENDERECO[campo]} (${titulo})`, id: `${prefixo}-${campo}` });
      }
    };
    endereco(c.sede, 'sede', 'sede');
    if (c.cobrancaDiferente.value) endereco(c.cobranca, 'cobranca', 'cobrança');
    if (!erros.length && this.form.invalid) erros.push({ rotulo: 'Confira os campos marcados em vermelho', id: 'razao-social' });
    return erros;
  }

  private foco(seletor: string): void {
    (this.elemento.nativeElement.querySelector(seletor) as HTMLElement | null)?.focus();
  }
}
